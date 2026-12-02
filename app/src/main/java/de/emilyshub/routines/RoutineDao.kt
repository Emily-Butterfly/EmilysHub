package de.emilyshub.routines

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import de.emilyshub.data.InputText
import de.emilyshub.places.Place
import de.emilyshub.reminders.Tone
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** An occurrence done on [date] at [time], of the routine called [name], as Tracking's suggestion from Heute names it (SPEC.md §17; #185). */
data class DoneOccurrence(val date: LocalDate, val time: LocalTime, val name: String)

/**
 * An occurrence with its routine, which says how it is reminded of, where, and how long it stays open, and the ids of
 * its routine's checklist items, which tell whether it can be run through (SPEC.md §2, Ablauf-Modus).
 */
data class OccurrenceOfRoutine(
    @Embedded val occurrence: Occurrence,
    @Relation(parentColumn = "routine_id", entityColumn = "id") val routine: Routine,
    @Relation(parentColumn = "routine_id", entityColumn = "routine_id") val routinePlaces: List<RoutinePlace>,
    @Relation(parentColumn = "routine_id", entityColumn = "routine_id", entity = ChecklistItem::class, projection = ["id"])
    val checklistItemIds: List<Long> = emptyList(),
) {
    /** The places it pops up at; none: everywhere. */
    val placeIds: Set<Long> get() = routinePlaces.map { it.placeId }.toSet()

    /**
     * Whether at its reminder time [time] it pops up only at its places: bound to some, and not popped up yet, at its
     * due time or waiting since. Once put off or popped up on arrival, it has popped up.
     */
    fun isHeldForPlaces(time: Instant, zone: ZoneId): Boolean =
        placeIds.isNotEmpty() && (occurrence.waiting || occurrence.remindAt == null && time == occurrence.reminderTime(zone))
}

/** An occurrence on Heute: with its routine, the routine's checklist, and what of it is ticked off on this occurrence. */
data class OccurrenceWithChecklist(
    @Embedded val occurrence: Occurrence,
    @Relation(parentColumn = "routine_id", entityColumn = "id") val routine: Routine,
    @Relation(parentColumn = "routine_id", entityColumn = "routine_id") val checklist: List<ChecklistItem>,
    @Relation(parentColumn = "id", entityColumn = "occurrence_id") val ticks: List<ChecklistTick>,
    @Relation(
        parentColumn = "routine_id",
        entityColumn = "id",
        associateBy = Junction(RoutinePlace::class, parentColumn = "routine_id", entityColumn = "place_id"),
    )
    val places: List<Place>,
) {
    /** The names of the places it waits for, in alphabetical order; none unless it is open and waits. */
    fun waitingFor(): List<String> = when {
        occurrence.waiting && occurrence.status == OccurrenceStatus.Open -> places.map { it.name }.sortedWith(InputText.byName)
        else -> emptyList()
    }

    /** The checklist in its order, each item ticked off on this occurrence or with all of it ticked off at once. */
    fun entries(): List<ChecklistEntry> {
        val ticked = ticks.map { it.itemId }.toSet()
        return checklist.sortedBy { it.position }.map {
            ChecklistEntry(it.id, it.text, ticked = occurrence.status == OccurrenceStatus.Done || it.id in ticked, minutes = it.minutes)
        }
    }
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines")
    fun observeAll(): Flow<List<Routine>>

    @Query("SELECT * FROM routines WHERE status = :status")
    suspend fun withStatus(status: RoutineStatus): List<Routine>

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun get(id: Long): Routine?

    @Insert
    suspend fun insert(routine: Routine): Long

    @Update
    suspend fun update(routine: Routine)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun delete(id: Long)

    /** The routines [active] that have no occurrence on [date] yet. */
    @Query(
        """
        SELECT * FROM routines
        WHERE status = :active AND NOT EXISTS (SELECT 1 FROM occurrences WHERE routine_id = routines.id AND date = :date)
        """,
    )
    suspend fun unplannedOn(date: LocalDate, active: RoutineStatus = RoutineStatus.Active): List<Routine>

    @Query("UPDATE routines SET status = :status WHERE id = :id")
    suspend fun setRoutineStatus(id: Long, status: RoutineStatus)

    /** Makes the routine [active] again, planned from [from] on. */
    @Query("UPDATE routines SET status = :active, planned_from = :from WHERE id = :id")
    suspend fun reactivate(id: Long, from: Instant, active: RoutineStatus = RoutineStatus.Active)

    @Query("SELECT * FROM occurrences WHERE routine_id = :routineId AND status = :open")
    suspend fun openOccurrences(routineId: Long, open: OccurrenceStatus = OccurrenceStatus.Open): List<Occurrence>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOccurrences(occurrences: List<Occurrence>)

    @Query("SELECT * FROM occurrences WHERE id = :id")
    suspend fun occurrence(id: Long): Occurrence?

    @Query("SELECT routine_id, date, status FROM occurrences")
    fun observeOutcomes(): Flow<List<OccurrenceOutcome>>

    /** How the occurrences from [from] on ended, for the flame (#108). */
    @Query("SELECT routine_id, date, status FROM occurrences WHERE date >= :from")
    suspend fun outcomesFrom(from: LocalDate): List<OccurrenceOutcome>

    /**
     * The occurrences done from [from] to [to] with [energy], as they were done (#184), each with its routine's name: for
     * Tracking's suggestion from Heute (SPEC.md §17; #185).
     */
    @Query(
        "SELECT occurrences.date AS date, occurrences.time AS time, routines.name AS name FROM occurrences " +
            "JOIN routines ON routines.id = occurrences.routine_id " +
            "WHERE occurrences.status = :done AND occurrences.energy = :energy AND occurrences.date BETWEEN :from AND :to",
    )
    suspend fun doneOfEnergy(energy: Energy, from: LocalDate, to: LocalDate, done: OccurrenceStatus = OccurrenceStatus.Done): List<DoneOccurrence>

    /** The day of the first occurrence, if there is one. */
    @Query("SELECT MIN(date) FROM occurrences")
    suspend fun firstDate(): LocalDate?

    /** The days of the occurrences done from [from] on, once for each, for the heatmap (#108). */
    @Query("SELECT date FROM occurrences WHERE status = :done AND date >= :from")
    fun observeDoneFrom(from: LocalDate, done: OccurrenceStatus = OccurrenceStatus.Done): Flow<List<LocalDate>>

    @Query("SELECT routine_id, date, status FROM occurrences WHERE routine_id = :routineId")
    fun observeOutcomesOf(routineId: Long): Flow<List<OccurrenceOutcome>>

    @Query("SELECT routine_id, date, status FROM occurrences WHERE routine_id = :routineId")
    suspend fun outcomesOf(routineId: Long): List<OccurrenceOutcome>

    /** The routines hanging under goals (SPEC.md §6), each with how its occurrences ended. */
    @Transaction
    @Query("SELECT * FROM routines WHERE goal_id IS NOT NULL")
    fun observeWithGoal(): Flow<List<RoutineWithOutcomes>>

    /** The routines hanging under the goal, each with how its occurrences ended. */
    @Transaction
    @Query("SELECT * FROM routines WHERE goal_id = :goalId")
    suspend fun withGoal(goalId: Long): List<RoutineWithOutcomes>

    /** Every routine's occurrences on [date] and after, and those put off, whenever they were due. */
    @Query("SELECT * FROM occurrences WHERE date >= :date OR remind_at IS NOT NULL")
    suspend fun occurrencesToRemindFrom(date: LocalDate): List<Occurrence>

    /** The open occurrences from [from] to [to], and those put off, whenever they were due. */
    @Transaction
    @Query("SELECT * FROM occurrences WHERE status = :open AND (date BETWEEN :from AND :to OR remind_at IS NOT NULL)")
    suspend fun openToRemind(from: LocalDate, to: LocalDate, open: OccurrenceStatus): List<OccurrenceOfRoutine>

    /** Every open occurrence, whenever it was due. */
    @Transaction
    @Query("SELECT * FROM occurrences WHERE status = :open")
    suspend fun allOpen(open: OccurrenceStatus): List<OccurrenceOfRoutine>

    @Transaction
    @Query("SELECT * FROM occurrences WHERE id IN (:ids)")
    suspend fun occurrencesWithRoutines(ids: Collection<Long>): List<OccurrenceOfRoutine>

    @Transaction
    @Query("SELECT * FROM occurrences WHERE id = :id")
    fun observeOccurrenceWithRoutine(id: Long): Flow<OccurrenceOfRoutine?>

    @Query("SELECT * FROM occurrences WHERE routine_id = :routineId AND date = :date")
    suspend fun occurrencesOn(routineId: Long, date: LocalDate): List<Occurrence>

    /** The routine's occurrences on [date] and after. */
    @Query("SELECT * FROM occurrences WHERE routine_id = :routineId AND date >= :date")
    suspend fun occurrencesFrom(routineId: Long, date: LocalDate): List<Occurrence>

    /** Moves it to [time], where it is reminded of at that time again. */
    @Query("UPDATE occurrences SET time = :time, remind_at = NULL WHERE id = :id")
    suspend fun moveOccurrence(id: Long, time: LocalTime)

    /** Keeps [at] as when the occurrence's run was first started, unless one was started before. */
    @Query("UPDATE occurrences SET run_started_at = :at WHERE id = :id AND run_started_at IS NULL")
    suspend fun startRun(id: Long, at: Instant)

    @Query("UPDATE occurrences SET remind_at = :until WHERE id = :id")
    suspend fun putOff(id: Long, until: Instant)

    @Query("DELETE FROM occurrences WHERE id IN (:ids)")
    suspend fun deleteOccurrences(ids: Collection<Long>)

    /**
     * Sets the status of the occurrences [ids] not [missed]: once missed, one stays so. One set so is no longer skipped
     * by another of its group ([cover]). One set [done] keeps the energy its routine asks now, one done already the one
     * it was done with, and one not done none (SPEC.md §1, §8; #184). Only [OccurrenceLifecycle] calls this, which keeps
     * what hangs on a status.
     */
    @Query("UPDATE occurrences SET status = :status, covered_by = NULL, $ENERGY_DONE WHERE id IN (:ids) AND status != :missed")
    suspend fun setStatuses(
        ids: Collection<Long>,
        status: OccurrenceStatus,
        missed: OccurrenceStatus = OccurrenceStatus.Missed,
        done: OccurrenceStatus = OccurrenceStatus.Done,
    )

    /** Sets the status of [ids] as [setStatuses] does, of those missed too: for one caught up late (SPEC.md §1). */
    @Query("UPDATE occurrences SET status = :status, covered_by = NULL, $ENERGY_DONE WHERE id IN (:ids)")
    suspend fun setStatusesEvenIfMissed(ids: Collection<Long>, status: OccurrenceStatus, done: OccurrenceStatus = OccurrenceStatus.Done)

    /** Makes [day] a Schontag (#168); nothing if it is one already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRestDay(day: RestDay)

    /** [date] is no Schontag any more (#168). */
    @Query("DELETE FROM rest_days WHERE date = :date")
    suspend fun deleteRestDay(date: LocalDate)

    /** Whether [date] is a Schontag (#168). */
    @Query("SELECT EXISTS(SELECT 1 FROM rest_days WHERE date = :date)")
    suspend fun isRestDay(date: LocalDate): Boolean

    /** Whether [date] is a Schontag (#168), as it changes. */
    @Query("SELECT EXISTS(SELECT 1 FROM rest_days WHERE date = :date)")
    fun observeIsRestDay(date: LocalDate): Flow<Boolean>

    /** The Schontage from [from] on (#168). */
    @Query("SELECT date FROM rest_days WHERE date >= :from ORDER BY date")
    suspend fun restDaysFrom(from: LocalDate): List<LocalDate>

    /** All Schontage (#168), as they change, for the statistics' calendar. */
    @Query("SELECT date FROM rest_days ORDER BY date")
    fun observeAllRestDays(): Flow<List<LocalDate>>

    /**
     * The occurrences on a Schontag from [since] on that are to rest (#168): [restable], of a routine not due "Auch am
     * Schontag".
     */
    @Query(
        """
        SELECT occurrences.* FROM occurrences
        JOIN routines ON routines.id = occurrences.routine_id
        JOIN rest_days ON rest_days.date = occurrences.date
        WHERE rest_days.date >= :since AND routines.on_rest_days = 0 AND occurrences.status IN (:restable)
        """,
    )
    suspend fun toRest(since: LocalDate, restable: Collection<OccurrenceStatus>): List<Occurrence>

    /** The occurrences on [date] resting (#168). */
    @Query("SELECT * FROM occurrences WHERE date = :date AND status = :rested")
    suspend fun restingOn(date: LocalDate, rested: OccurrenceStatus = OccurrenceStatus.Rested): List<Occurrence>

    /** The routines in the coupled group [coupling], whatever their status. */
    @Query("SELECT id FROM routines WHERE coupling = :coupling")
    suspend fun inCoupling(coupling: Long): List<Long>

    /** Puts the routines [ids] into the coupled group [coupling], or into none. */
    @Query("UPDATE routines SET coupling = :coupling WHERE id IN (:ids)")
    suspend fun setCoupling(ids: Collection<Long>, coupling: Long?)

    /** The highest number a coupled group has; none if there is none. */
    @Query("SELECT MAX(coupling) FROM routines")
    suspend fun lastCoupling(): Long?

    /** The occurrences on [date] of the active routines of the coupled group [coupling], each with its routine. */
    @Transaction
    @Query(
        """
        SELECT occurrences.* FROM occurrences JOIN routines ON routines.id = occurrences.routine_id
        WHERE routines.coupling = :coupling AND routines.status = :active AND occurrences.date = :date
        """,
    )
    suspend fun coupledOn(coupling: Long, date: LocalDate, active: RoutineStatus = RoutineStatus.Active): List<OccurrenceOfRoutine>

    /** Skips [ids] as the occurrence [by] was done (SPEC.md §2). */
    @Query("UPDATE occurrences SET status = :skipped, covered_by = :by WHERE id IN (:ids)")
    suspend fun cover(ids: Collection<Long>, by: Long, skipped: OccurrenceStatus = OccurrenceStatus.Skipped)

    /** Opens again what the occurrences of the routine [routineId] skipped as they were done. */
    @Query(
        """
        UPDATE occurrences SET status = :open, covered_by = NULL
        WHERE covered_by IN (SELECT id FROM occurrences WHERE routine_id = :routineId)
        """,
    )
    suspend fun uncoverAllBy(routineId: Long, open: OccurrenceStatus = OccurrenceStatus.Open)

    /** Opens again what the occurrences [by] skipped as they were done. */
    @Query("UPDATE occurrences SET status = :open, covered_by = NULL WHERE covered_by IN (:by)")
    suspend fun uncover(by: Collection<Long>, open: OccurrenceStatus = OccurrenceStatus.Open)

    /** The occurrences from [from] to [to], each with its routine and checklist. */
    @Transaction
    @Query("SELECT * FROM occurrences WHERE date BETWEEN :from AND :to")
    fun observeOccurrencesWithChecklists(from: LocalDate, to: LocalDate): Flow<List<OccurrenceWithChecklist>>

    /** The occurrence with its routine and checklist; none once it is gone. */
    @Transaction
    @Query("SELECT * FROM occurrences WHERE id = :id")
    fun observeOccurrenceWithChecklist(id: Long): Flow<OccurrenceWithChecklist?>

    @Query("SELECT place_id FROM routine_places WHERE routine_id = :routineId")
    suspend fun placeIdsOf(routineId: Long): List<Long>

    @Query("DELETE FROM routine_places WHERE routine_id = :routineId")
    suspend fun unbindAll(routineId: Long)

    /** Binds the routine to those of [placeIds] that are still there: one deleted meanwhile is left out. */
    @Query("INSERT INTO routine_places (routine_id, place_id) SELECT :routineId, id FROM places WHERE id IN (:placeIds)")
    suspend fun bind(routineId: Long, placeIds: Collection<Long>)

    /** The tones the routines have, archived ones too, each once. */
    @Query("SELECT DISTINCT tone FROM routines")
    suspend fun tones(): List<Tone>

    /** Whether an active routine is bound to a place. */
    @Query(ANY_ACTIVE_BOUND)
    suspend fun anyActiveBound(active: RoutineStatus = RoutineStatus.Active): Boolean

    @Query(ANY_ACTIVE_BOUND)
    fun observeAnyActiveBound(active: RoutineStatus = RoutineStatus.Active): Flow<Boolean>

    @Query("UPDATE occurrences SET waiting = :waiting WHERE id IN (:ids)")
    suspend fun setWaiting(ids: Collection<Long>, waiting: Boolean)

    /** The open occurrences that wait for their routine's places, each with its routine. */
    @Transaction
    @Query("SELECT * FROM occurrences WHERE status = :open AND waiting")
    suspend fun openWaiting(open: OccurrenceStatus = OccurrenceStatus.Open): List<OccurrenceOfRoutine>

    /** They pop up [at] then, on arrival or bound to no place any more, and wait no more; their follow-ups count from then. */
    @Query("UPDATE occurrences SET waiting = 0, remind_at = :at WHERE id IN (:ids)")
    suspend fun popUp(ids: Collection<Long>, at: Instant)

    @Query("SELECT tag_id FROM routine_tags WHERE routine_id = :routineId")
    suspend fun tagIdsOf(routineId: Long): List<Long>

    @Query("SELECT * FROM routine_tags")
    fun observeRoutineTags(): Flow<List<RoutineTag>>

    @Query("DELETE FROM routine_tags WHERE routine_id = :routineId")
    suspend fun untagAll(routineId: Long)

    /** Gives the routine those of [tagIds] that are still there: one deleted meanwhile is left out. */
    @Query("INSERT INTO routine_tags (routine_id, tag_id) SELECT :routineId, id FROM tags WHERE id IN (:tagIds)")
    suspend fun tag(routineId: Long, tagIds: Collection<Long>)

    @Query("SELECT * FROM checklist_items WHERE routine_id = :routineId ORDER BY position")
    suspend fun checklist(routineId: Long): List<ChecklistItem>

    @Insert
    suspend fun insertChecklistItems(items: List<ChecklistItem>)

    @Update
    suspend fun updateChecklistItems(items: List<ChecklistItem>)

    /** Takes the routine's checklist items away, but those [kept]; with them go their ticks. */
    @Query("DELETE FROM checklist_items WHERE routine_id = :routineId AND id NOT IN (:kept)")
    suspend fun deleteChecklistItemsBut(routineId: Long, kept: Collection<Long>)

    /** The checklist items ticked off on the occurrence. */
    @Query("SELECT item_id FROM checklist_ticks WHERE occurrence_id = :occurrenceId")
    suspend fun ticks(occurrenceId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTicks(ticks: List<ChecklistTick>)

    @Query("DELETE FROM checklist_ticks WHERE occurrence_id = :occurrenceId AND item_id = :itemId")
    suspend fun deleteTick(occurrenceId: Long, itemId: Long)

    @Query("DELETE FROM checklist_ticks WHERE occurrence_id = :occurrenceId")
    suspend fun deleteTicks(occurrenceId: Long)
}

private const val ANY_ACTIVE_BOUND =
    "SELECT EXISTS (SELECT 1 FROM routine_places JOIN routines ON routines.id = routine_id WHERE routines.status = :active)"

/**
 * The energy an occurrence keeps as its status is set to `:status` (#184): the one it was done with while it stays done,
 * its routine's now as it is done, none otherwise.
 */
private const val ENERGY_DONE =
    "energy = CASE WHEN :status != :done THEN NULL WHEN status = :done THEN energy " +
        "ELSE (SELECT routines.energy FROM routines WHERE routines.id = occurrences.routine_id) END"
