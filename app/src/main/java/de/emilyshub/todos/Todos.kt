package de.emilyshub.todos

import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.places.Whereabouts
import de.emilyshub.reminders.Tone
import de.emilyshub.routines.ChecklistDraftItem
import de.emilyshub.routines.Locate
import de.emilyshub.routines.dueAt
import de.emilyshub.routines.today
import de.emilyshub.wishes.GoalWatch
import de.emilyshub.wishes.watchingGoals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.coroutines.CoroutineContext

/**
 * The to-dos (SPEC.md §5). [database] is only called on [io], since the first call opens it. Writes run to the end
 * once started, even if the screen that started them goes away, and [onChange] runs after each.
 */
class Todos(
    private val database: () -> HubDatabase,
    private val clock: Clock,
    private val io: CoroutineContext = Dispatchers.IO,
    private val onChange: suspend () -> Unit = {},
) {
    private val dao get() = database().todos()

    /** The open to-dos, each with its checklist, tags and places, in no order: the list orders them as chosen ([TodoOrder]). */
    fun open(): Flow<List<TodoWithDetails>> = flow { emitAll(dao.observeOpen()) }.flowOn(io)

    /** The to-dos ticked off, in the archive: the one done last first. Read only where the archive shows (#108). */
    fun archived(): Flow<List<Todo>> =
        flow { emitAll(dao.observeArchived().map { all -> all.sortedByDescending { it.doneAt } }) }.flowOn(io)

    /** How many to-dos are in the archive, counted without reading it (#108). */
    fun archivedCount(): Flow<Int> = flow { emitAll(dao.observeArchivedCount()) }.flowOn(io)

    /** When each to-do in the archive was ticked off, in no order: for the statistics (SPEC.md §8). */
    fun ticked(): Flow<List<Instant>> = flow { emitAll(dao.observeDoneSince(Instant.EPOCH)) }.distinctUntilChanged().flowOn(io)

    /**
     * When the to-dos were ticked off on [from] or later, as it is in [zone], in no order: for the heatmap (#108). Anew
     * once one is ticked off or opened again, not as others change.
     */
    fun ticked(from: LocalDate, zone: ZoneId): Flow<List<Instant>> = flow {
        emitAll(dao.observeDoneSince(readFrom(from)).map { all -> all.filter { !today(it, zone).isBefore(from) } })
    }.distinctUntilChanged().flowOn(io)

    /** The days in [zone] the to-dos ticked off on [from] or later were ticked off on, once: for the flame (#108). */
    suspend fun tickedDays(from: LocalDate, zone: ZoneId): List<LocalDate> = withContext(io) {
        dao.doneSince(readFrom(from)).map { today(it, zone) }.filter { !it.isBefore(from) }
    }

    /** The day in [zone] the first to-do ticked off was ticked off on, if one was. */
    suspend fun firstTicked(zone: ZoneId): LocalDate? = withContext(io) { dao.firstDone()?.let { today(it, zone) } }

    /** Once at once, then each time a to-do changes. */
    fun changes(): Flow<Unit> = flow { emitAll(database().invalidationTracker.createFlow("todos").map {}) }.flowOn(io)

    /**
     * The to-dos on Heute of [date]: those due by then, still open or ticked off that day, each [DueTodo.overdue] as
     * [isOverdue] says at [now], and waiting for its places once its time or day has come, as [arrive] has it.
     */
    fun dueOn(date: LocalDate, now: Instant): Flow<List<DueTodo>> = openOrDoneFrom(date) { all ->
        all.filter { (todo) ->
            val due = todo.dueDate
            due != null && !due.isAfter(date) && openOrDoneOn(todo, date)
        }.map { it.toDue(now) }
    }

    /** Whether [todo] is still open, or was ticked off on [date], so that it stays on Heute for the rest of that day. */
    private fun openOrDoneOn(todo: Todo, date: LocalDate): Boolean = todo.doneAt.let { it == null || today(it, clock.zone) == date }

    /** As it stands on Heute at [now]: [DueTodo.overdue] as [isOverdue] says, and waiting for its places once its time has come. */
    private fun TodoWithDetails.toDue(now: Instant): DueTodo {
        val waiting = todo.doneAt == null && todo.reminding.waiting && waitsFromDueOrWake(todo, now)
        return DueTodo(
            todo.id, todo.title, todo.due, todo.priority, done = todo.doneAt != null, overdue = isOverdue(todo, now),
            checklist(), if (waiting) placeNames else emptyList(), todo.recurrence, todo.end, todo.seriesNumber,
            dueUntil = todo.dueUntil,
            energy = todo.energy,
        )
    }

    /**
     * The to-dos under "Demnächst" on Heute of [date] (SPEC.md §1): due on a later day, but within as many days as they
     * show before it, still open or ticked off that day; on their day they are among those [dueOn] it instead. In the
     * order they are due, those without a time first on a day.
     */
    fun upcoming(date: LocalDate, now: Instant): Flow<List<DueTodo>> = openOrDoneFrom(date) { all ->
        all.filter { (todo) ->
            val due = todo.dueDate
            val before = todo.showsDaysBefore
            due != null && before != null && due.isAfter(date) && !due.isAfter(date.plusDays(before.toLong())) &&
                openOrDoneOn(todo, date)
        }
            .sortedWith(compareBy<TodoWithDetails> { it.todo.dueDate }.thenBy(nullsFirst()) { it.todo.dueTime })
            .map { it.toDue(now) }
    }

    /** The to-do, or null once it is deleted. */
    suspend fun get(id: Long): Todo? = withContext(io) { dao.get(id) }

    /**
     * The to-do [id] as it is saved, to edit (SPEC.md §5), read at once: with its checklist, tags and places, and which of
     * its series it is; null once it is deleted.
     */
    suspend fun editing(id: Long): TodoEditing? = withContext(io) {
        database().withTransaction {
            dao.get(id)?.let { todo ->
                val draft = todo.toDraft(dao.checklist(id), dao.tagIdsOf(id).toSet(), dao.placeIdsOf(id).toSet())
                TodoEditing(id, draft, todo.seriesNumber)
            }
        }
    }

    /** Saves [draft] as [editing] has it: a new to-do, or the changes to the one opened; refused, with nothing saved, for its problems. */
    suspend fun save(editing: TodoEditing, draft: TodoDraft): Saving<TodoProblem> {
        val problems = draft.problems
        if (problems.isNotEmpty()) return Saving.Refused(problems)
        val id = editing.id ?: return Saving.Saved(create(draft))
        update(id, draft)
        return Saving.Saved(id)
    }

    /** The to-do's checklist, in its order. */
    suspend fun checklist(id: Long): List<TodoChecklistItem> = withContext(io) { dao.checklist(id) }

    /** The to-do's tags (SPEC.md §8). */
    suspend fun tagIdsOf(id: Long): Set<Long> = withContext(io) { dao.tagIdsOf(id).toSet() }

    /** The places the to-do reminds at (SPEC.md §4); none: by its time only. */
    suspend fun placeIdsOf(id: Long): Set<Long> = withContext(io) { dao.placeIdsOf(id).toSet() }

    /**
     * A new to-do, open, reminding as [Reminding] describes; refuses a draft with problems, which the editor shows
     * before. Under a goal, it is a part of it, which opens that goal again if it was done.
     */
    suspend fun create(draft: TodoDraft): Long = write { insert(checked(draft)) }

    /**
     * A to-do made of the goal [goalId] (SPEC.md §6), read and made at once: with its title, description and tags,
     * hanging under it, as [create] makes one; none once the goal is deleted.
     */
    suspend fun ofGoal(goalId: Long): Long? = write {
        database().withTransaction {
            val goals = database().wishes()
            val goal = goals.get(goalId) ?: return@withTransaction null
            insert(checked(TodoDraft(goal.title, goal.description, tagIds = goals.tagIdsOf(goalId).toSet(), goalId = goalId)))
        }
    }

    /** The to-do [cleaned] makes, as [create] tells. */
    private suspend fun insert(cleaned: TodoDraft): Long =
        database().withTransaction {
            watchingGoals { watch ->
                val goalId = database().wishes().stillThere(cleaned.goalId)
                dao.insert(cleaned.copy(goalId = goalId).toTodo()).also { id ->
                    // As it is made, before anything else of it, which could name it to the watch as it is then.
                    watch.todoAdded(id)
                    saveChecklist(id, cleaned.checklist)
                    saveTags(id, cleaned.tagIds)
                    savePlaces(id, cleaned.placeIds)
                    rearm(id, cleaned.due, cleaned.wake)
                }
            }
        }

    /**
     * Changes the to-do as [draft] has it, as [create] checks it; checklist items kept keep their ticks. A new due, wake
     * time or new places set its reminder anew, as for one just created; other changes leave it as it is.
     */
    suspend fun update(id: Long, draft: TodoDraft) = write {
        val cleaned = checked(draft)
        database().withTransaction {
            watchingGoals { watch ->
                val todo = dao.get(id) ?: return@watchingGoals
                watch.todo(id)
                val placesBefore = dao.placeIdsOf(id).toSet()
                val goalId = database().wishes().stillThere(cleaned.goalId)
                // Due on the same day still, a to-do moved to the weekend stays due until its Sunday.
                val dueUntil = todo.dueUntil.takeIf { cleaned.due.date == todo.dueDate }
                dao.update(cleaned.copy(goalId = goalId).toTodo(id, todo.doneAt, todo.reminding, todo.nextId, todo.seriesNumber).copy(dueUntil = dueUntil))
                saveTags(id, cleaned.tagIds)
                savePlaces(id, cleaned.placeIds)
                val placesChanged = dao.placeIdsOf(id).toSet() != placesBefore
                if (cleaned.due != todo.due || cleaned.wake != todo.wake || placesChanged) rearm(id, cleaned.due, cleaned.wake)
                // Last, as all of it ticked off brings the next of one coming again, with its tags and places as saved.
                saveChecklist(id, cleaned.checklist)
            }
        }
    }

    /**
     * Ticks the to-do off, into the archive (SPEC.md §5), as [finish] has it; its checklist counts as ticked off with it.
     * One ticked off already stays as it is.
     */
    suspend fun markDone(id: Long) = write {
        database().withTransaction {
            val todo = dao.get(id)?.takeIf { it.doneAt == null } ?: return@withTransaction
            finish(todo)
        }
    }

    /**
     * Ticks the to-do off late, as done yesterday (SPEC.md §1, Gestern nachtragen), at [endOf] it, as [finish] has it:
     * one coming again from when it was done comes again from yesterday. Only one open and due by yesterday; undone, as
     * on Heute, by [reopen].
     */
    suspend fun markDoneYesterday(id: Long) = write {
        database().withTransaction {
            val yesterday = today().minusDays(1)
            val todo = dao.get(id)?.takeIf { it.doneAt == null && it.dueBy(yesterday) } ?: return@withTransaction
            finish(todo, doneAt = endOf(yesterday))
        }
    }

    /**
     * Ticks an item of the checklist of a to-do of yesterday off, or unticks it, as [tick] does on Heute, but with all
     * of it ticked off, it is done yesterday, as [markDoneYesterday] has it. Only one due by yesterday, open or done
     * that day.
     */
    suspend fun tickYesterday(todoId: Long, itemId: Long, ticked: Boolean): Boolean = write {
        database().withTransaction {
            val yesterday = today().minusDays(1)
            val todo = dao.get(todoId)?.takeIf { it.dueBy(yesterday) && openOrDoneOn(it, yesterday) } ?: return@withTransaction false
            tick(todo, itemId, ticked, doneAt = endOf(yesterday))
        }
    }

    /** When what is ticked off late on [date] counts as done (SPEC.md §1): at 23:59 that day, in the time zone now. */
    fun endOf(date: LocalDate): Instant = dueAt(date, LATE, clock.zone).toInstant()

    /** Whether it is due on [date] or before. */
    private fun Todo.dueBy(date: LocalDate): Boolean = dueDate?.isAfter(date) == false

    /**
     * Opens the to-do again, out of the archive, as [openAgain] has it. What of its checklist was ticked off stays so,
     * unless all of it was, as that made it done.
     */
    suspend fun reopen(id: Long) = write {
        database().withTransaction {
            val todo = dao.get(id) ?: return@withTransaction
            if (dao.checklist(id).allTicked()) dao.setAllTicked(id, ticked = false)
            openAgain(todo)
        }
    }

    /** Deletes the to-do for good, with its checklist, tags and places; its goal is settled without it. */
    suspend fun delete(id: Long) = write {
        database().withTransaction {
            if (dao.get(id) == null) return@withTransaction
            watchingGoals { watch ->
                watch.todo(id)
                dao.delete(id)
            }
        }
    }

    /**
     * Moves the open to-do to [date] (SPEC.md §1, Menü je Eintrag): only the day it is due changes, its time stays, and
     * waking some days before comes along. Its reminder is set anew, as after a change of its due in the editor; one
     * coming again moves alone, as there, and its series, ending on a day before [date], ends on [date] instead. Tells
     * how it moved, to [undo] it; nothing for one done or gone, or already due that day, which stays as it is.
     */
    suspend fun moveTo(id: Long, date: LocalDate): TodoMove? = moveTo(id, MoveTarget(date))

    /** Moves the open to-do to [target] as [moveTo] a day does: to the weekend, due from its Saturday until its Sunday. */
    suspend fun moveTo(id: Long, target: MoveTarget): TodoMove? = write {
        database().withTransaction {
            val todo = dao.get(id)?.takeIf { it.doneAt == null } ?: return@withTransaction null
            val date = target.date
            val to = todo.due.movedTo(date)
            if (to == todo.due && target.until == todo.dueUntil) return@withTransaction null
            val endedOn = todo.endsOn?.takeIf { todo.recurrence != null && it.isBefore(date) }
            TodoMove(id, from = todo.due, to = to, endedOn = endedOn, fromUntil = todo.dueUntil, toUntil = target.until).also {
                setDue(todo, to, endsOn = if (endedOn != null) date else todo.endsOn, until = target.until)
            }
        }
    }

    /**
     * Undoes the [move]: the to-do is due as it was before, and its series ends where it did, unless it is done or its
     * due was changed again meanwhile; an end changed again meanwhile stays.
     */
    suspend fun undo(move: TodoMove) = write {
        database().withTransaction {
            val todo = dao.get(move.todoId)?.takeIf { it.doneAt == null && it.due == move.to && it.dueUntil == move.toUntil }
                ?: return@withTransaction
            val endsOn = move.endedOn?.takeIf { todo.endsOn == move.to.date } ?: todo.endsOn
            setDue(todo, move.from, endsOn, until = move.fromUntil)
        }
    }

    /**
     * Sets the to-do due as [due] says, [until] a Sunday if over a weekend, its series ending on [endsOn], all else as
     * it is, and its reminder anew.
     */
    private suspend fun setDue(todo: Todo, due: Due, endsOn: LocalDate?, until: LocalDate?) {
        dao.update(todo.copy(dueDate = due.date, dueTime = (due as? Due.At)?.time, dueUntil = until, endsOn = endsOn))
        rearm(todo.id, due, todo.wake)
    }

    /** Puts the to-do's reminder off ("Später"): it pops up again at [until], anywhere. */
    suspend fun putOff(id: Long, until: Instant) = write { dao.putOff(id, until) }

    /**
     * The open to-dos to remind of after [after] and up to [until] (SPEC.md §3), at their wake time, at their due time or
     * when put off to, by that time and their title. One waiting for its places pops up at its time only where [locate]
     * says the device is at one of them, and waits on elsewhere, for [arrive]; [locate] is only asked when that matters,
     * about the places that do. Not reported as a change: the reminders do this themselves.
     */
    suspend fun remindersDue(after: Instant, until: Instant, locate: Locate): List<TodoReminder> =
        withContext(io + NonCancellable) {
            val due = dao.open()
                .mapNotNull { details ->
                    reminderMoments(details.todo).firstOrNull { it.isAfter(after) && !it.isAfter(until) }?.let { time -> details to time }
                }
                .sortedWith(compareBy<Pair<TodoWithDetails, Instant>> { it.second }.thenBy(InputText.byName) { it.first.todo.title })
                .map { it.first }
            val held = due.filter { it.waitsForPlaces }
            val whereabouts = if (held.isEmpty()) Whereabouts.Unknown else locate(held.flatMap { it.placeIds }.toSet())
            val shown = due.filter { it !in held || whereabouts.allows(it.placeIds) }
            dao.stopWaiting(shown.map { it.todo.id })
            // Held back as surely elsewhere: arriving at one of its places from now on is arriving.
            dao.setAway((held - shown.toSet()).map { it.todo.id }, away = true)
            shown.map(TodoWithDetails::toReminder)
        }

    /**
     * Arrived at a place (SPEC.md §4): the open to-dos waiting for one of the places [locate] says the device is at, once
     * their time or day has come or without either, are to pop up now and wait no more, as [remindersDue] then has them.
     * Returns them. [locate] is only asked while one waits, about the places it waits for. Not reported as a change: the
     * reminders do this themselves.
     */
    suspend fun arrive(locate: Locate): List<TodoReminder> = withContext(io + NonCancellable) {
        val now = now()
        val waiting = dao.openWaiting().filter { it.waitsForPlaces && waitsFromDueOrWake(it.todo, now) }
        if (waiting.isEmpty()) return@withContext emptyList()
        val whereabouts = locate(waiting.flatMap { it.placeIds }.toSet())
        val (arrived, elsewhere) = waiting.partition { whereabouts.allows(it.placeIds) }
        dao.setAway(elsewhere.map { it.todo.id }, away = true)
        popUp(arrived, now)
    }

    /**
     * The to-dos waiting for places they are bound to no more, as those were deleted, wait no more: those waiting already
     * pop up now, as on arrival; the others remind at their time, anywhere. Not reported as a change: the reminders do
     * this themselves.
     */
    suspend fun releaseFromPlaces() = withContext(io + NonCancellable) {
        val now = now()
        val (waitingAlready, ahead) = dao.openWaiting().filter { it.placeIds.isEmpty() }.partition { waitsFromDueOrWake(it.todo, now) }
        dao.stopWaiting(ahead.map { it.todo.id })
        popUp(waitingAlready, now)
    }

    /**
     * Looked around, as the reminders do every so often to notice arriving (SPEC.md §4): an open to-do waiting for its
     * places is seen away from them where [locate] says the device is surely elsewhere, and has arrived once it is surely
     * at one of them after that. Then it pops up, as on [arrive], if its time or day has come; arriving before is not
     * arriving then. Being at one of them already, or maybe, is not arriving. Returns those popping up. [locate] is only
     * asked while one waits, about the places it waits for. Not reported as a change: the reminders do this themselves.
     */
    suspend fun lookAround(locate: Locate): List<TodoReminder> = withContext(io + NonCancellable) {
        val waiting = dao.openWaiting().filter { it.waitsForPlaces }
        if (waiting.isEmpty()) return@withContext emptyList()
        val whereabouts = locate(waiting.flatMap { it.placeIds }.toSet())
        val there = waiting.filter { whereabouts.surelyAt(it.placeIds) }
        val arrived = there.filter { it.seenAway }
        dao.setAway(waiting.filter { !whereabouts.allows(it.placeIds) }.map { it.todo.id }, away = true)
        dao.setAway(there.map { it.todo.id }, away = false)
        val now = now()
        popUp(arrived.filter { waitsFromDueOrWake(it.todo, now) }, now)
    }

    /** The tones the open to-dos have (SPEC.md §3), each once, for their channels; a done one reminds no more. */
    suspend fun tones(): Set<Tone> = withContext(io) { dao.openTones().toSet() }

    /** Whether an open to-do waits for its places, so that arriving at one matters. */
    suspend fun anyWaiting(): Boolean = withContext(io) { dao.anyOpenWaiting() }

    /**
     * Whether looking around is needed: an open to-do waits, its time or day come, for a place where only looking tells
     * arriving, one with a GPS area. Joining a WLAN tells arriving at the others.
     */
    suspend fun needsLookingAround(): Boolean = withContext(io) {
        val now = now()
        dao.openWaiting().any { it.waitsForPlaces && waitsFromDueOrWake(it.todo, now) && it.places.any { place -> place.area != null } }
    }

    /** Of [ids], the to-dos to remind of now: open and popped up, not put off or set anew since. */
    suspend fun stillDue(ids: Collection<Long>): List<TodoReminder> = withContext(io) {
        val now = now()
        dao.withDetails(ids).filter { isReminding(it.todo, now) }.map(TodoWithDetails::toReminder)
    }

    /**
     * The to-do's reminder while it is to remind of, as [stillDue] has it, as it changes; null once it is done, put off,
     * set anew or gone. For its full-screen alarm, which shows it until then.
     */
    fun reminder(id: Long): Flow<TodoReminder?> = flow {
        emitAll(dao.observeWithDetails(id).map { details -> details?.takeIf { isReminding(it.todo, now()) }?.toReminder() })
    }.flowOn(io)

    /**
     * When the reminders have something to do for a to-do next after [after]: pop it up, at its time or when put off to,
     * or begin to look around for one waiting for its places, as its day begins; none if never.
     */
    suspend fun nextAlarm(after: Instant): Instant? = withContext(io) {
        dao.open().flatMap { reminderMoments(it.todo) + listOfNotNull(waitBegins(it)) }.filter { it.isAfter(after) }.minOrNull()
    }

    /**
     * When a to-do due on a day, waiting for its places, begins to wait: as its day begins, unless it is still to wake,
     * when it begins to wait at its wake time, as the reminders know already.
     */
    private fun waitBegins(details: TodoWithDetails): Instant? = (details.todo.due as? Due.On)
        ?.takeIf { details.waitsForPlaces && wakeMoment(details.todo) == null }
        ?.date?.atStartOfDay(clock.zone)?.toInstant()

    /**
     * Ticks an item of the to-do's checklist off, or unticks it, and tells whether that ticked the to-do off: with all
     * of it ticked off, the to-do is done. Unticking one of a to-do done opens it again, the others still ticked off,
     * as [openAgain] has it.
     */
    suspend fun tick(todoId: Long, itemId: Long, ticked: Boolean): Boolean = write {
        database().withTransaction {
            val todo = dao.get(todoId) ?: return@withTransaction false
            tick(todo, itemId, ticked, doneAt = now())
        }
    }

    /** Ticks the item [itemId] of [todo]'s checklist off, or unticks it, as [tick] has it; all ticked off, done at [doneAt]. */
    private suspend fun tick(todo: Todo, itemId: Long, ticked: Boolean, doneAt: Instant): Boolean {
        val todoId = todo.id
        if (dao.checklist(todoId).none { it.id == itemId }) return false
        val done = todo.doneAt != null
        return when {
            ticked && !done -> {
                dao.setTicked(itemId, ticked = true)
                doneIfAllTicked(todoId, doneAt)
            }
            // Done as a whole, every item counts as ticked off until one is unticked.
            !ticked && done -> {
                dao.setAllTicked(todoId, ticked = true)
                dao.setTicked(itemId, ticked = false)
                openAgain(todo)
                false
            }
            !ticked -> {
                dao.setTicked(itemId, ticked = false)
                false
            }
            else -> false
        }
    }

    /** Whether [wake], for a to-do [due] then, is gone by now, so that saving it would not wake after all. */
    fun isPast(wake: WakeTime, due: Due): Boolean = wake.moment(due, clock.zone)?.isAfter(now()) == false

    private fun now(): Instant = clock.instant()

    /** The local date now; it changes at midnight in the phone's current time zone. */
    fun today(): LocalDate = dayOf(now())

    /** The local date of [moment], such as the day a to-do was ticked off. */
    private fun dayOf(moment: Instant): LocalDate = today(moment, clock.zone)

    /** The next full hour, for a time due to start from: 08:00 at 07:10, and midnight of the next day at 23:10. */
    fun nextFullHour(): LocalDateTime = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS).plusHours(1)

    /**
     * Whether [todo] is open at [now] after it was due: after its day, or after the minute of its time; moved to the
     * weekend, only after its Sunday, whatever its time.
     */
    fun isOverdue(todo: Todo, now: Instant): Boolean {
        val due = todo.due
        todo.dueUntil?.let { until -> return todo.doneAt == null && until.isBefore(dayOf(now)) }
        return todo.doneAt == null && when (due) {
            Due.None -> false
            is Due.On -> due.date.isBefore(dayOf(now))
            is Due.At -> !now.isBefore(instantOf(due).plus(1, ChronoUnit.MINUTES))
        }
    }

    /** The moment of [due] in the phone's current time zone. */
    private fun instantOf(due: Due.At): Instant = dueAt(due.date, due.time, clock.zone).toInstant()

    /**
     * When [todo] pops up, anywhere or waiting for its places, in order: at its wake time and at its due time, those still
     * ahead when it was saved; put off ("Später"), when it was put off to, and of those only what comes after.
     */
    private fun reminderMoments(todo: Todo): List<Instant> {
        val scheduled = listOfNotNull(
            wakeMoment(todo),
            (todo.due as? Due.At)?.takeIf { todo.reminding.remindsAtDueTime }?.let(::instantOf),
        ).sorted()
        val putOffTo = todo.reminding.remindAt ?: return scheduled
        return listOf(putOffTo) + scheduled.filter { it.isAfter(putOffTo) }
    }

    /** Whether [todo] is open and its reminder has popped up by [now], not put off since or set anew to come. */
    private fun isReminding(todo: Todo, now: Instant): Boolean =
        todo.doneAt == null && !todo.reminding.waiting && reminderMoments(todo).any { !it.isAfter(now) }

    /** When [todo] wakes, if it is still to wake, as it was ahead when saved. */
    private fun wakeMoment(todo: Todo): Instant? = todo.wake?.takeIf { todo.reminding.remindsAtWakeTime }?.moment(todo.due, clock.zone)

    /**
     * Whether [todo] waits for its places at [now]: from its time on, from its day on, or always without either. One still
     * to wake waits from its wake time on instead, or from its due time if that comes first.
     */
    private fun waitsFromDueOrWake(todo: Todo, now: Instant): Boolean {
        val wake = wakeMoment(todo) ?: return waitsFrom(todo.due, now)
        return !wake.isAfter(now) || (todo.due is Due.At && waitsFrom(todo.due, now))
    }

    /** Whether a to-do [due] then waits for its places at [now]: from its time on, from its day on, or always without. */
    private fun waitsFrom(due: Due, now: Instant): Boolean = when (due) {
        Due.None -> true
        is Due.On -> !due.date.isAfter(dayOf(now))
        is Due.At -> !instantOf(due).isAfter(now)
    }

    /** [todos] pop up [now], by the alarm, and wait no more; returns their reminders, by title. */
    private suspend fun popUp(todos: List<TodoWithDetails>, now: Instant): List<TodoReminder> {
        dao.popUp(todos.map { it.todo.id }, at = now)
        return todos.sortedWith(compareBy(InputText.byName) { it.todo.title }).map(TodoWithDetails::toReminder)
    }

    /** Sets the to-do's reminder anew, as [Reminding] has it for one just saved [due] then, waking as [wake] says. */
    private suspend fun rearm(id: Long, due: Due, wake: WakeTime?) {
        val now = now()
        val remindsAtDueTime = due is Due.At && instantOf(due).isAfter(now)
        val remindsAtWakeTime = wake?.moment(due, clock.zone)?.isAfter(now) == true
        dao.rearm(id, remindsAtDueTime, remindsAtWakeTime, waiting = dao.placeIdsOf(id).isNotEmpty())
    }

    /** Ticks the to-do off if all of its checklist is, as [finish] has it, and tells whether it did. */
    private suspend fun doneIfAllTicked(todoId: Long, doneAt: Instant = now()): Boolean =
        dao.checklist(todoId).allTicked().also { allTicked -> if (allTicked) dao.get(todoId)?.let { finish(it, doneAt) } }

    /**
     * Ticks the to-do, open, off at [doneAt], now unless caught up late, and settles its goal (SPEC.md §6): done if that was the last part open. One coming
     * again (SPEC.md §5) comes again at once as the next, due as its recurrence says, with all of it but the ticks of its
     * checklist, reminding as one just saved; the notes linked to it are linked to the next too. The next takes its
     * place in its goal, which stays as it is: the one done stays in the goal as a part done before, no part of it any
     * more.
     */
    private suspend fun finish(todo: Todo, doneAt: Instant = now()) = watchingGoals { watch ->
        watch.todo(todo.id)
        val recurrence = todo.recurrence
        val due = todo.dueDate
        val nextDue = due?.let { recurrence?.nextDue(it, dayOf(doneAt)) }
        // Not again without a recurrence, nor once its series has come as often or as long as its end allows.
        if (nextDue == null || !todo.comesAgainOn(nextDue)) {
            dao.setDoneAt(todo.id, doneAt)
            return@watchingGoals
        }
        val next = todo.comingNext(nextDue)
        val nextId = dao.insert(next)
        // In its place in its goal: as it was at the start of the change, so that one moved there by it counts as moved.
        watch.todoTakingPlaceOf(nextId, replaced = todo.id)
        dao.insertChecklistItems(dao.checklist(todo.id).map { it.copy(id = 0, todoId = nextId, ticked = false) })
        dao.tag(nextId, dao.tagIdsOf(todo.id))
        dao.bind(nextId, dao.placeIdsOf(todo.id))
        database().notes().copyTodoLinks(from = todo.id, to = nextId)
        rearm(nextId, next.due, next.wake)
        dao.update(todo.copy(doneAt = doneAt, nextId = nextId))
    }

    /**
     * Opens the to-do, ticked off, again, to remind anew as one just saved, and settles its goal (SPEC.md §6). If the
     * next came in its place and is still as it came, that one goes again, and this one takes its place back. Otherwise,
     * with the next changed or ticked off since, it opens as a to-do of its own, coming again no more, so that the series
     * goes on once only.
     */
    private suspend fun openAgain(todo: Todo) = watchingGoals { watch ->
        val next = todo.nextId?.let { dao.get(it) }
        val takingBack = next != null && isAsItCame(next, todo)
        // Taking its place back from the next, it is a part of its goal as the next was: nothing changes for that.
        if (takingBack) watch.todoTakingPlaceOf(todo.id, replaced = checkNotNull(next).id) else watch.todo(todo.id)
        val reopened = todo.copy(doneAt = null, nextId = null, recurrence = todo.recurrence.takeIf { next == null || takingBack })
        if (takingBack) dao.delete(checkNotNull(next).id)
        dao.update(reopened)
        rearm(todo.id, todo.due, todo.wake)
    }

    /**
     * Whether [next], come in the place of [todo] when that was ticked off, is still as it came: unchanged, with nothing
     * of its checklist ticked off, and linked to the same notes.
     */
    private suspend fun isAsItCame(next: Todo, todo: Todo): Boolean {
        val done = todo.doneAt ?: return false
        val due = todo.dueDate ?: return false
        val recurrence = todo.recurrence ?: return false
        val cameAs = todo.comingNext(recurrence.nextDue(due, dayOf(done))).copy(id = next.id)
        val checklist = dao.checklist(next.id)
        return next.copy(reminding = Reminding()) == cameAs &&
            checklist.none { it.ticked } &&
            checklist.map { it.text } == dao.checklist(todo.id).map { it.text } &&
            dao.tagIdsOf(next.id).toSet() == dao.tagIdsOf(todo.id).toSet() &&
            dao.placeIdsOf(next.id).toSet() == dao.placeIdsOf(todo.id).toSet() &&
            database().notes().noteIdsOfTodo(next.id).toSet() == database().notes().noteIdsOfTodo(todo.id).toSet()
    }

    /**
     * Saves the to-do's checklist as [items] has it, in that order: an item with the id of one saved changes it and
     * keeps its tick; the others are new, and the saved ones not among them go. An open to-do with all that is left
     * ticked off is done then.
     */
    private suspend fun saveChecklist(todoId: Long, items: List<ChecklistDraftItem>) {
        val saved = dao.checklist(todoId).associateBy { it.id }
        val checklist = items.mapIndexed { position, item ->
            val kept = saved[item.id]
            TodoChecklistItem(kept?.id ?: 0, todoId, position, item.text, ticked = kept?.ticked ?: false)
        }
        val (keeping, new) = checklist.partition { it.id != 0L }
        dao.deleteChecklistItemsBut(todoId, kept = keeping.map { it.id })
        dao.updateChecklistItems(keeping)
        dao.insertChecklistItems(new)
        if (dao.get(todoId)?.doneAt == null) doneIfAllTicked(todoId)
    }

    /** Runs [change] to to-dos, which it names to the watch, and settles their goals (SPEC.md §6) once it is over. */
    private suspend fun <T> watchingGoals(change: suspend (GoalWatch) -> T): T = database().watchingGoals(today(), change)

    private suspend fun saveTags(todoId: Long, tagIds: Set<Long>) {
        dao.untagAll(todoId)
        dao.tag(todoId, tagIds)
    }

    private suspend fun savePlaces(todoId: Long, placeIds: Set<Long>) {
        dao.unbindAll(todoId)
        dao.bind(todoId, placeIds)
    }

    /**
     * What [select] makes of the open to-dos and those ticked off on [date] or later, in any time zone: not the whole
     * archive (#108). It sorts out which were ticked off on [date] where the phone is now.
     */
    private fun <T> openOrDoneFrom(date: LocalDate, select: (List<TodoWithDetails>) -> T): Flow<T> =
        flow { emitAll(dao.observeOpenOrDoneSince(readFrom(date)).map(select)) }.flowOn(io)

    private suspend fun <T> write(block: suspend () -> T): T = withContext(io + NonCancellable) { block().also { onChange() } }

    private fun checked(draft: TodoDraft): TodoDraft {
        require(draft.problems.isEmpty()) { "Invalid to-do: ${draft.problems}" }
        return draft.cleaned()
    }

    /** Whether there is a checklist and all of it is ticked off. */
    private fun List<TodoChecklistItem>.allTicked() = isNotEmpty() && all { it.ticked }
}

/** The minute of a day that what is caught up on it late counts as done at (SPEC.md §1, Gestern nachtragen). */
private val LATE: LocalTime = LocalTime.of(23, 59)

/**
 * From when to read what was ticked off on [date] or later, in any time zone (#108): the day before's start in UTC,
 * before [date] starts anywhere, by far more than the second the text it is kept as is exact to.
 */
private fun readFrom(date: LocalDate): Instant = date.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
