package de.emilyshub.routines

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.emilyshub.data.InputText
import de.emilyshub.reminders.RemindingStyle
import de.emilyshub.reminders.Tone
import de.emilyshub.wishes.Wish
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * A routine (SPEC.md §2): due at each of its [times] on the days its [repetition] says, reminding again of what
 * is left open as its [followUps] say, and missing what is still open once its time [window] ends; all that
 * while its [status] is active. Its checklist is kept apart, as [ChecklistItem]s. It can hang under a goal, its
 * [goalId] (SPEC.md §6), and count towards it by what it aims at, its [target].
 */
@Entity(
    tableName = "routines",
    foreignKeys = [
        ForeignKey(entity = Wish::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index(value = ["goal_id"]), Index(value = ["coupling"])],
)
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    /** One or more, in the order of the day. */
    val times: List<LocalTime>,
    val repetition: Repetition,
    /**
     * When its times and repetition took effect: on creation or their last change. Occurrences are only
     * planned from then on, so neither a new routine nor a change makes anything overdue.
     */
    @ColumnInfo(name = "planned_from") val plannedFrom: Instant,
    /** How often and how far apart it reminds again of an occurrence left open; takes effect at once. */
    @Embedded(prefix = "follow_up_") val followUps: FollowUps = FollowUps(),
    /** How its reminders come: full screen or not, its name on the lock screen or not, and their tone (SPEC.md §3). */
    @Embedded val style: RemindingStyle = RemindingStyle(),
    /** How long each occurrence can be caught up on before it is missed. */
    @Embedded(prefix = "window_") val window: TimeWindow = TimeWindow(),
    /** Shown with it in the list and on Heute; it changes nothing else. */
    @ColumnInfo(defaultValue = "'normal'") val priority: Priority = Priority.Normal,
    /** Only an active routine is planned and reminded of; what it has done, skipped or missed stays all the same. */
    @ColumnInfo(defaultValue = "'active'") val status: RoutineStatus = RoutineStatus.Active,
    /** The goal it is part of, if any; deleting that goal leaves it hanging at none. */
    @ColumnInfo(name = "goal_id") val goalId: Long? = null,
    /**
     * What it aims at for its goal, if anything; saved only with a goal. One whose goal was deleted keeps it, counting
     * for nothing, until saved again. Without, it only shows with its goal.
     */
    val target: RoutineTarget? = null,
    /** Its last day, if it ends (SPEC.md §2): due on none after; once that day is over, it goes to the archive. */
    @ColumnInfo(name = "ends_on") val endsOn: LocalDate? = null,
    /**
     * The group of routines it is coupled with (SPEC.md §2), by its number, if it is: one of them done on a day is
     * enough for all of them. Set by [Routines] from [RoutineDraft.coupledWith], never by the draft itself.
     */
    val coupling: Long? = null,
    /**
     * The language whose day's workload of cards, once done, does its open occurrence of that day (SPEC.md §2, §15;
     * #106); none: it is ticked off by hand only. Let go of when that language is archived or deleted.
     */
    @ColumnInfo(name = "vocabulary_language_id") val vocabularyLanguageId: Long? = null,
    /**
     * Whether it is due on a Schontag as on any other day ("Auch am Schontag", SPEC.md §2; #168), as one for medicine
     * would be; without, it rests on a Schontag ([OccurrenceStatus.Rested]).
     */
    @ColumnInfo(name = "on_rest_days", defaultValue = "0") val onRestDays: Boolean = false,
    /** The entry of Tracking it opens, if any ("Öffnet in Tracking", SPEC.md §2; #169); none: it opens Heute as any other. */
    @ColumnInfo(name = "opens_tracking") val opensTracking: OpensTracking? = null,
    /** How much each of its occurrences asks of the day ("Energie", SPEC.md §2; #183); none: it counts nothing. */
    val energy: Energy? = null,
    /**
     * The Lernen subject whose day's workload, once done, automatically completes this routine's open occurrence of
     * that day (#199); none: ticked off by hand (or by vocabulary). Cleared when that subject is archived or deleted.
     */
    @ColumnInfo(name = "learning_subject_id") val learningSubjectId: Long? = null,
) {
    /** The times it is due on [date]; none if its repetition skips that day, or it has ended by then. */
    fun timesOn(date: LocalDate): List<LocalTime> =
        if (repetition.isDueOn(date) && endsOn?.let(date::isAfter) != true) times else emptyList()

    /** The times on [date] that are due from [plannedFrom] on, the routine's day as it is first planned. */
    fun plannedTimesOn(date: LocalDate, zone: ZoneId): List<LocalTime> =
        timesOn(date).filter { isDueAtOrAfter(plannedFrom, date, it, zone) }

    /** Its occurrence at [time] on [date] as it is planned: open. */
    fun occurrenceAt(date: LocalDate, time: LocalTime) =
        Occurrence(routineId = id, date = date, time = time, status = OccurrenceStatus.Open)

    /** When the time window of its [occurrence] ends: if still open then, it is missed. */
    fun windowEnd(occurrence: Occurrence, zone: ZoneId): Instant = window.end(occurrence.date, occurrence.time, zone)

    /** Whether the time window of its [occurrence] has ended at [now]. */
    fun windowEnded(occurrence: Occurrence, now: Instant, zone: ZoneId): Boolean = !windowEnd(occurrence, zone).isAfter(now)

    /**
     * When its [occurrence] is reminded of while it stays open: at its reminder time and at the follow-ups
     * after it, before its window ends.
     */
    fun reminderTimes(occurrence: Occurrence, zone: ZoneId): List<Instant> {
        val windowEnd = windowEnd(occurrence, zone)
        return followUps.from(occurrence.reminderTime(zone)).filter { it.isBefore(windowEnd) }
    }

    /** Whether its [occurrence] is to be reminded of at [now]: still open, its reminder time come, its window not ended. */
    fun isDue(occurrence: Occurrence, now: Instant, zone: ZoneId): Boolean =
        occurrence.status == OccurrenceStatus.Open &&
            !occurrence.reminderTime(zone).isAfter(now) &&
            !windowEnded(occurrence, now, zone)
}

/** Whether a routine is in use (SPEC.md §2, Status): paused for a while, or archived, out of the way. */
enum class RoutineStatus(val stored: String) {
    Active("active"),
    Paused("paused"),
    Archived("archived"),
}

/** How an occurrence ended (SPEC.md §2, Tracking); open until then. */
enum class OccurrenceStatus(val stored: String) {
    Open("open"),
    Done("done"),
    Skipped("skipped"),
    Missed("missed"),

    /** Dropped for the day with "Heute nicht" (SPEC.md §2): counts like missed, but was decided. */
    Dropped("dropped"),

    /**
     * Resting on a Schontag (SPEC.md §1, §2; #168): open, missed or dropped on that day, of a routine not due "Auch am
     * Schontag". Like a day paused, it neither counts nor breaks a streak, and reminds of nothing; it can still be ticked
     * off, and is done then like any other.
     */
    Rested("rested"),
    ;

    /** Whether its occurrence's checklist can be ticked: not once it was skipped, missed or dropped. */
    val checklistTickable: Boolean get() = this == Open || this == Done || this == Rested
}

/**
 * A Schontag (SPEC.md §1; #168): a bad day on which the routines not due "Auch am Schontag" rest, and no streak breaks.
 * Set for today or yesterday, and taken back on the same days.
 */
@Entity(tableName = "rest_days")
data class RestDay(@PrimaryKey val date: LocalDate)

/**
 * One time a routine is due (a "Fälligkeit"): on a [date] at a local [time]. Kept apart from the
 * routine, so that its status stays as it was when the routine changes later.
 */
@Entity(
    tableName = "occurrences",
    foreignKeys = [
        ForeignKey(entity = Routine::class, parentColumns = ["id"], childColumns = ["routine_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["routine_id", "date", "time"], unique = true), Index(value = ["date"])],
)
data class Occurrence(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "routine_id") val routineId: Long,
    val date: LocalDate,
    val time: LocalTime,
    val status: OccurrenceStatus,
    /** When to remind of it instead of its due time, once it was put off ("Später") or arrived at its place. */
    @ColumnInfo(name = "remind_at") val remindAt: Instant? = null,
    /** Whether it waits for its routine's places: it came due elsewhere and pops up on arrival (SPEC.md §4). */
    @ColumnInfo(defaultValue = "0") val waiting: Boolean = false,
    /** Skipped as one of its coupled routines was done that day (SPEC.md §2): that one's occurrence, by its id. */
    @ColumnInfo(name = "covered_by") val coveredBy: Long? = null,
    /**
     * When a run through its checklist was first started (SPEC.md §2, Ablauf-Modus), for the stopwatch to count on from
     * it when the run is taken up again; none while none was.
     */
    @ColumnInfo(name = "run_started_at") val runStartedAt: Instant? = null,
    /**
     * The energy it was done with (SPEC.md §1, §8; #184): its routine's as it was ticked off, so that a week gone by stays
     * as it was when the routine's energy changes later; none while it is not done.
     */
    val energy: Energy? = null,
) {
    /** When it is reminded of: at its due time, or when it was put off to. */
    fun reminderTime(zone: ZoneId): Instant = remindAt ?: dueAt(date, time, zone).toInstant()
}

/** How an occurrence of a routine ended on its day, or that it is still open, as the statistics need it (SPEC.md §8). */
data class OccurrenceOutcome(
    @ColumnInfo(name = "routine_id") val routineId: Long,
    val date: LocalDate,
    val status: OccurrenceStatus,
)

/** A routine with how its occurrences ended, or that they are still open, read together so that the two always fit. */
data class RoutineWithOutcomes(
    @Embedded val routine: Routine,
    @Relation(parentColumn = "id", entityColumn = "routine_id", entity = Occurrence::class)
    val outcomes: List<OccurrenceOutcome>,
)

/**
 * An open occurrence to remind of (SPEC.md §3): its routine's [name], when it is due, when its time window ends, and how
 * it reminds ([style]): a joint one full screen if any of them is, with the tone of the one it is posted for. With the occurrences of the routines coupled with it due at the same time, [together], it is their
 * joint reminder (SPEC.md §3), and its occurrence the one it is posted for.
 */
data class Reminder(
    val occurrenceId: Long,
    val name: String,
    val dueAt: ZonedDateTime,
    val windowEnd: Instant,
    val style: RemindingStyle = RemindingStyle(),
    val together: List<JointOccurrence> = emptyList(),
    /** The routine of its own occurrence. */
    val routineId: Long,
    /** Whether its routine has a checklist, to run through (SPEC.md §2, Ablauf-Modus). */
    val hasChecklist: Boolean = false,
    /** How far apart its routine's follow-ups come, which "Starten" puts it off by. */
    val followUpEvery: Duration = FollowUps().every,
    /** The entry of Tracking its routine opens, if any (#169). */
    val opensTracking: OpensTracking? = null,
) {
    /**
     * Whether "Starten" can run through its checklist (SPEC.md §2, Ablauf-Modus): of a routine with a checklist alone; a
     * joint reminder has none.
     */
    val startable: Boolean get() = hasChecklist && together.isEmpty()

    /** Whether "Eintragen" opens its routine's entry of Tracking (#169): of a routine that opens one, alone; a joint one does not. */
    val tracks: Boolean get() = opensTracking != null && together.isEmpty()

    /** Each occurrence it reminds of, its own first, with its routine's name. */
    val occurrences: List<JointOccurrence>
        get() = listOf(JointOccurrence(occurrenceId, name, style.nameOnLockScreen)) + together

    /** What it is called: its routine's name, or those of all it reminds of, by name. */
    val title: String
        get() = occurrences.map { it.name }.sortedWith(InputText.byName).joinToString(" · ")

    /** Whether the lock screen may show its [title] and time: only if each routine it reminds of allows it. */
    val titleOnLockScreen: Boolean get() = occurrences.all { it.nameOnLockScreen }
}

/**
 * An occurrence a joint reminder reminds of (SPEC.md §3), with its routine's [name] and whether that allows its name on
 * the lock screen.
 */
data class JointOccurrence(val occurrenceId: Long, val name: String, val nameOnLockScreen: Boolean)

/**
 * An occurrence on the Heute list, with its routine's name, the moment it is due, its routine's checklist, and the
 * names of the places it waits for, if it waits, its last day, if it ends, and the name of the routine coupled with it
 * whose being done skipped it, if one did.
 */
data class DueRoutine(
    val occurrenceId: Long,
    val routineId: Long,
    val name: String,
    val dueAt: ZonedDateTime,
    val status: OccurrenceStatus,
    val priority: Priority,
    val checklist: List<ChecklistEntry> = emptyList(),
    val waitingFor: List<String> = emptyList(),
    val endsOn: LocalDate? = null,
    val coveredBy: String? = null,
    /** The language whose day's workload of cards does it, if any (SPEC.md §15; #106). */
    val vocabulary: VocabularyLanguage? = null,
    /** The entry of Tracking its routine opens, if any (#169). */
    val opensTracking: OpensTracking? = null,
    /**
     * How much it asks of the day (SPEC.md §1, §2; #183, #184), if anything: what its routine asks, or once done, what it
     * was done with.
     */
    val energy: Energy? = null,
    /** The day it is the occurrence of, which Heute's "Energie heute" counts it for (SPEC.md §1; #183): one of the day
     * before still in its time window counts for that day, not again for today.
     */
    val date: LocalDate = dueAt.toLocalDate(),
    /** The Lernen subject whose day's workload does this routine, if any (#199). */
    val learning: LearningSubjectLink? = null,
)

/** The language a routine is done by, its cards' workload done (SPEC.md §15; #106): by its id and [name]. */
data class VocabularyLanguage(val languageId: Long, val name: String)

/** The Lernen subject a routine is done by once its Tagespensum is complete (#199): by its [subjectId] and [name]. */
data class LearningSubjectLink(val subjectId: Long, val name: String)
