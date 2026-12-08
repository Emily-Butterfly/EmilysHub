package de.emilyshub.routines

import de.emilyshub.data.InputText
import de.emilyshub.reminders.RemindingStyle
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class DraftProblem {
    NameMissing,
    NameTooLong,
    DescriptionTooLong,
    TimesMissing,
    TooManyTimes,
    WeekdaysMissing,
    IntervalOutOfRange,
    FollowUpCountOutOfRange,
    FollowUpIntervalOutOfRange,
    WindowOutOfRange,
    ChecklistTooLong,
    ChecklistItemTooLong,

    /** An item's minutes for the Ablauf-Modus (SPEC.md §2) are a whole number from 1 to 180. */
    ChecklistMinutesOutOfRange,
    TargetOutOfRange,
    EndDateTooEarly,

    /** Due once, on a date whose times are all over: it would never come (SPEC.md §2). */
    GoneBy,

    /** Coupled with others (SPEC.md §2), it has to have exactly one time a day. */
    CoupledNeedsOneTime,
}

/**
 * A routine as typed into the editor, before it is checked. The checks apply to the [cleaned]
 * draft, and saving refuses a draft with [problems] (SPEC.md §9: strict input checks).
 * Serializable, so that the editor keeps it across rotation and the app lock.
 */
data class RoutineDraft(
    val name: String,
    val description: String,
    val times: List<LocalTime>,
    val repetition: Repetition,
    val followUps: FollowUps = FollowUps(),
    /** How its reminders come (SPEC.md §3). */
    val style: RemindingStyle = RemindingStyle(),
    val window: TimeWindow = TimeWindow(),
    val priority: Priority = Priority.Normal,
    /** Its sub-items ("Unterpunkte") in their order, ticked off one by one on each occurrence. */
    val checklist: List<ChecklistDraftItem> = emptyList(),
    /** Its tags; one deleted meanwhile is left out on saving. */
    val tagIds: Set<Long> = emptySet(),
    /** The places it pops up at, any of them; none: everywhere. One deleted meanwhile is left out on saving. */
    val placeIds: Set<Long> = emptySet(),
    /** The goal it is part of (SPEC.md §6), if any; one deleted meanwhile is left out on saving. */
    val goalId: Long? = null,
    /** What it aims at for its goal, if anything; left out without a goal. */
    val target: RoutineTarget? = null,
    /** Its last day, if it ends; none for one due once. */
    val endsOn: LocalDate? = null,
    /**
     * The other routines it is coupled with (SPEC.md §2), all of its group; none: it is in none. Only with one time a
     * day, as are they: one with several is left out on saving, as is one deleted meanwhile.
     */
    val coupledWith: Set<Long> = emptySet(),
    /** "Erledigt durch Vokabeln" (SPEC.md §2, §15): the language whose day's workload done does it; none: "Nein". */
    val vocabularyLanguageId: Long? = null,
    /** "Auch am Schontag" (SPEC.md §2; #168): due on a Schontag too, rather than resting. */
    val onRestDays: Boolean = false,
    /** "Öffnet in Tracking" (SPEC.md §2; #169): the entry its reminder and menu open; none: "Nichts". */
    val opensTracking: OpensTracking? = null,
    /** "Energie" (SPEC.md §2; #183): how much each occurrence asks of the day; none: "keine". */
    val energy: Energy? = null,
    /** "Erledigt durch Lernen" (#199): the Lernen subject whose day's workload done completes it; none: "Nein". */
    val learningSubjectId: Long? = null,
) : Serializable {

    /** What keeps it from being saved, whenever it is; [Routines.problems] adds what depends on the day. */
    val problems: Set<DraftProblem>
        get() = with(cleaned()) {
            buildSet {
                if (!InputText.isVisible(name)) add(DraftProblem.NameMissing)
                if (InputText.lengthOf(name) > NAME_MAX) add(DraftProblem.NameTooLong)
                if (InputText.lengthOf(description) > DESCRIPTION_MAX) add(DraftProblem.DescriptionTooLong)
                if (times.isEmpty()) add(DraftProblem.TimesMissing)
                if (times.size > TIMES_MAX) add(DraftProblem.TooManyTimes)
                when (val repetition = repetition) {
                    is Repetition.Weekdays -> if (repetition.days.isEmpty()) add(DraftProblem.WeekdaysMissing)
                    is Repetition.EveryNDays -> if (repetition.days !in INTERVAL_DAYS) add(DraftProblem.IntervalOutOfRange)
                    Repetition.Daily, is Repetition.Once -> Unit
                }
                if (followUps.count !in FollowUps.COUNTS) add(DraftProblem.FollowUpCountOutOfRange)
                if (followUps.everyMinutes !in FollowUps.MINUTES) add(DraftProblem.FollowUpIntervalOutOfRange)
                if (window.hours !in TimeWindow.HOURS) add(DraftProblem.WindowOutOfRange)
                if (checklist.size > CHECKLIST_MAX) add(DraftProblem.ChecklistTooLong)
                if (checklist.any { InputText.lengthOf(it.text) > CHECKLIST_ITEM_MAX }) add(DraftProblem.ChecklistItemTooLong)
                if (checklist.any { it.minutes != null && it.minutes !in Checklists.MINUTES }) add(DraftProblem.ChecklistMinutesOutOfRange)
                target?.let { if (it.count !in RoutineTarget.COUNTS) add(DraftProblem.TargetOutOfRange) }
                if (coupledWith.isNotEmpty() && times.size != 1) add(DraftProblem.CoupledNeedsOneTime)
            }
        }

    /**
     * Without surrounding spaces; the name and each checklist item on a single line, empty items left out; the
     * times in the order of the day, each once; without follow-ups, the default distance between them, and until
     * midnight, the default hours: neither is shown then. Without a goal, it aims at nothing.
     */
    fun cleaned() = copy(
        name = InputText.singleLine(name),
        description = InputText.multiLine(description).trimStart(),
        times = times.distinct().sorted(),
        followUps = if (followUps.count == 0) FollowUps(count = 0) else followUps,
        window = if (window.untilMidnight) TimeWindow(untilMidnight = true) else window,
        checklist = checklist.map(ChecklistDraftItem::cleaned).filter { InputText.isVisible(it.text) },
        target = target.takeIf { goalId != null },
        endsOn = endsOn.takeIf { repetition !is Repetition.Once },
    )

    /** The routine this draft makes, [id] if it is saved already, with its times planned [from] then on. */
    fun toRoutine(id: Long = 0, plannedFrom: Instant, status: RoutineStatus = RoutineStatus.Active) =
        Routine(
            id, name, description, times, repetition, plannedFrom, followUps, style, window, priority, status, goalId, target, endsOn,
            vocabularyLanguageId = vocabularyLanguageId, onRestDays = onRestDays, opensTracking = opensTracking, energy = energy,
            learningSubjectId = learningSubjectId,
        )

    companion object {
        const val NAME_MAX = 80
        const val DESCRIPTION_MAX = 1000

        /** One every hour. */
        const val TIMES_MAX = 24

        /** Every day is "daily"; a year is the longest gap. */
        val INTERVAL_DAYS = 2..365

        const val CHECKLIST_MAX = Checklists.ITEMS_MAX
        const val CHECKLIST_ITEM_MAX = Checklists.ITEM_LENGTH_MAX
    }
}

/**
 * An item of a checklist as typed into the editor; [id] if it is saved already, so that it keeps its ticks. A routine's
 * item may have [minutes] for the Ablauf-Modus (SPEC.md §2); a to-do's never has.
 */
data class ChecklistDraftItem(val id: Long = 0, val text: String, val minutes: Int? = null) : Serializable {
    /** On a single line, without surrounding spaces. */
    fun cleaned() = copy(text = InputText.singleLine(text))
}

/** The routine with its [checklist], tags, places and the routines it is [coupledWith], as the editor starts out. */
fun Routine.toDraft(
    checklist: List<ChecklistItem>,
    tagIds: Set<Long>,
    placeIds: Set<Long>,
    coupledWith: Set<Long> = emptySet(),
) = RoutineDraft(
    name, description, times, repetition, followUps, style, window, priority,
    checklist.map { ChecklistDraftItem(it.id, it.text, it.minutes) }, tagIds, placeIds, goalId, target, endsOn, coupledWith,
    vocabularyLanguageId, onRestDays, opensTracking, energy, learningSubjectId,
)
