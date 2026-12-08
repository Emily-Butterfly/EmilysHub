package de.emilyshub.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.inbox.Inbox
import de.emilyshub.inbox.Sorting
import de.emilyshub.languages.Language
import de.emilyshub.languages.Languages
import de.emilyshub.notes.NoteLink
import de.emilyshub.notes.Notes
import de.emilyshub.places.Places
import de.emilyshub.reminders.ToneCollection
import de.emilyshub.routines.DraftProblem
import de.emilyshub.routines.FollowUps
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.routines.RoutineEditing
import de.emilyshub.routines.RoutineStatus
import de.emilyshub.routines.Routines
import de.emilyshub.routines.TimeWindow
import de.emilyshub.tags.Tags
import de.emilyshub.todos.RecurrenceEnd
import de.emilyshub.ui.differsAsSaved
import de.emilyshub.ui.fields.ChecklistFields
import de.emilyshub.ui.fields.EndFields
import de.emilyshub.ui.fields.EnergyField
import de.emilyshub.ui.fields.GoalField
import de.emilyshub.ui.fields.LengthHint
import de.emilyshub.ui.fields.MoreOptions
import de.emilyshub.ui.fields.PlacesField
import de.emilyshub.ui.fields.PriorityField
import de.emilyshub.ui.fields.SaveBar
import de.emilyshub.ui.fields.TagsField
import de.emilyshub.ui.fields.energyOption
import de.emilyshub.ui.fields.goalOption
import de.emilyshub.ui.fields.placesOption
import de.emilyshub.ui.fields.priorityOption
import de.emilyshub.ui.fields.rememberFirstField
import de.emilyshub.ui.fields.styleOptions
import de.emilyshub.ui.fields.tagsOption
import de.emilyshub.ui.languages.VocabularyField
import de.emilyshub.ui.languages.rememberOfferedLanguages
import de.emilyshub.ui.notes.LinkedNotes
import de.emilyshub.ui.rememberClosing
import de.emilyshub.ui.rememberLeaving
import de.emilyshub.ui.rememberToday
import de.emilyshub.ui.reminders.RemindingStyleFields
import de.emilyshub.wishes.Wishes
import java.io.Serializable
import java.time.LocalTime

/** Which routine the editor shows. Serializable, so that the open editor survives rotation and the lock. */
sealed interface RoutineEditorTarget : Serializable {
    data object New : RoutineEditorTarget

    /** A new one, of an entry of the inbox sorted in (SPEC.md §16), which leaves the inbox once this is saved. */
    data class FromInbox(val sorting: Sorting) : RoutineEditorTarget

    data class Edit(val routineId: Long) : RoutineEditorTarget
}

/**
 * Creates or changes a routine with its times, repetition, how it reminds and how long it can be caught up on, and the
 * goal it is part of with what it aims at for that (SPEC.md §6). Leaving with changes asks whether to save them; a tag made
 * here ([TagsField]) is saved at once, like one made in the settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    routines: Routines,
    day: Day,
    wishes: Wishes,
    tags: Tags,
    places: Places,
    notes: Notes,
    inbox: Inbox,
    languages: Languages,
    learning: de.emilyshub.learning.Learning,
    target: RoutineEditorTarget,
    tones: ToneCollection,
    onClose: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewPlace: () -> Unit,
) {
    val routineId = (target as? RoutineEditorTarget.Edit)?.routineId
    val sorting = (target as? RoutineEditorTarget.FromInbox)?.sorting
    // What is edited, as it was saved: known at once for a new one, read first for one saved.
    var editing by rememberSaveable { mutableStateOf(if (routineId == null) RoutineEditing.New else null) }
    var draft by rememberSaveable {
        val name = sorting?.title.orEmpty()
        mutableStateOf(RoutineDraft(name, description = sorting?.rest.orEmpty(), times = listOf(DEFAULT_TIME), repetition = Repetition.Daily))
    }
    // The form as a new one starts out, to tell whether anything was typed.
    val fresh = rememberSaveable { draft }
    // Only after a first try to save, so that a fresh form does not start out in red.
    var showMissingName by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // Folded also for one saved, so that the editor always looks the same; its summary names what is set.
    var moreOptions by rememberSaveable { mutableStateOf(false) }
    val today = rememberToday(day)

    val opened = editing
    if (opened == null) {
        LaunchedEffect(routineId) {
            val saved = routines.editing(checkNotNull(routineId))
            if (saved == null) {
                onClose()
            } else {
                draft = checkNotNull(saved.original)
                editing = saved
            }
        }
        return
    }

    val cleaned = draft.cleaned()
    // Read anew on each change, and as the day turns: an end or a date can pass while it shows.
    val problems = routines.problems(opened, draft)
    // How the routine is in use; none for a new one.
    val status = opened.status
    // Does [work] and closes the editor, once.
    val closeWith = rememberClosing(onClose)
    val firstField = rememberFirstField(new = routineId == null)
    val save = {
        if (problems.isNotEmpty()) {
            showMissingName = true
            // A problem in what is folded away unfolds it, to be seen.
            if (problems.any { it !in UNFOLDED }) moreOptions = true
            firstField.saveFailed(atField = DraftProblem.NameMissing in problems || DraftProblem.NameTooLong in problems)
        } else {
            val saved = draft
            closeWith {
                // An entry of the inbox sorted in leaves it now, not before.
                if (routines.save(opened, saved) is Saving.Saved && sorting != null) inbox.sortedOut(sorting.entryId)
            }
        }
    }
    val leave = rememberLeaving(
        closing = closeWith,
        changed = { differsAsSaved(draft, opened.original ?: fresh, RoutineDraft::cleaned) },
        onSave = save,
        onDiscard = onClose,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (routineId == null) R.string.routine_new else R.string.routine_edit),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (routineId != null) {
                        IconButton(onClick = { confirmingDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                    if (routineId != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_actions))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                val paused = status == RoutineStatus.Paused
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (paused) R.string.routine_resume else R.string.routine_pause)) },
                                    onClick = {
                                        menuOpen = false
                                        closeWith { if (paused) routines.resume(routineId) else routines.pause(routineId) }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.routine_archive)) },
                                    onClick = {
                                        menuOpen = false
                                        closeWith { routines.archive(routineId) }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = { SaveBar(onSave = save) },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val focusManager = LocalFocusManager.current
            OutlinedTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it) },
                label = { Text(stringResource(R.string.routine_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                // What follows is chosen by tapping (times, repetition), so the keyboard goes: moving on would come
                // round to the name again, as the only field to take the focus on a touch screen.
                keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus() }),
                isError = DraftProblem.NameTooLong in problems || (showMissingName && DraftProblem.NameMissing in problems),
                supportingText = {
                    when {
                        showMissingName && DraftProblem.NameMissing in problems -> Text(stringResource(R.string.routine_name_missing))
                        else -> LengthHint(InputText.lengthOf(cleaned.name), RoutineDraft.NAME_MAX)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(firstField.requester),
            )
            TimesFields(draft.times, onChange = { draft = draft.copy(times = it) })
            RepetitionFields(draft.repetition, today, DraftProblem.GoneBy in problems, onChange = { draft = draft.copy(repetition = it) })
            if (draft.repetition !is Repetition.Once) {
                val end = draft.endsOn?.let(RecurrenceEnd::OnDate) ?: RecurrenceEnd.Never
                val tooEarly = DraftProblem.EndDateTooEarly in problems
                EndFields(end, earliest = today, tooEarly = tooEarly, onChange = {
                    draft = draft.copy(endsOn = (it as? RecurrenceEnd.OnDate)?.date)
                })
            }
            ChecklistFields(draft.checklist, onChange = { draft = draft.copy(checklist = it) }, withMinutes = true)
            val offeredLanguages = rememberOfferedLanguages(languages)
            val offeredSubjects = de.emilyshub.ui.learning.rememberOfferedSubjects(learning)
            MoreOptions(
                expanded = moreOptions,
                onExpandedChange = { moreOptions = it },
                summary = optionsSet(cleaned, places, wishes, offeredLanguages, offeredSubjects),
                available = stringResource(R.string.more_options_routine),
            ) {
                OutlinedTextField(
                    value = draft.description,
                    onValueChange = { draft = draft.copy(description = it) },
                    label = { Text(stringResource(R.string.routine_description)) },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = DraftProblem.DescriptionTooLong in problems,
                    supportingText = { LengthHint(InputText.lengthOf(cleaned.description), RoutineDraft.DESCRIPTION_MAX) },
                    modifier = Modifier.fillMaxWidth(),
                )
                PriorityField(draft.priority, onChange = { draft = draft.copy(priority = it) })
                EnergyField(draft.energy, onChange = { draft = draft.copy(energy = it) })
                TagsField(tags, draft.tagIds, onChange = { draft = draft.copy(tagIds = it) })
                PlacesField(
                    places = places,
                    selected = draft.placeIds,
                    hintNone = R.string.routine_places_everywhere,
                    hintChosen = R.string.routine_places_chosen,
                    onChange = { draft = draft.copy(placeIds = it) },
                    onNewPlace = onNewPlace,
                )
                GoalField(
                    wishes = wishes,
                    selected = draft.goalId,
                    label = R.string.goal_field,
                    none = R.string.goal_field_none,
                    onChange = { draft = draft.copy(goalId = it) },
                )
                if (draft.goalId != null) TargetFields(draft.target, onChange = { draft = draft.copy(target = it) })
                CouplingField(routines, routineId, draft.times.size, draft.coupledWith, onChange = { draft = draft.copy(coupledWith = it) })
                VocabularyField(offeredLanguages, draft.vocabularyLanguageId, onChange = { draft = draft.copy(vocabularyLanguageId = it) })
                de.emilyshub.ui.learning.LearningSubjectField(
                    offered = offeredSubjects,
                    selected = draft.learningSubjectId,
                    onChange = { draft = draft.copy(learningSubjectId = it) },
                )
                OnRestDaysField(draft.onRestDays, onChange = { draft = draft.copy(onRestDays = it) })
                OpensTrackingField(draft.opensTracking, onChange = { draft = draft.copy(opensTracking = it) })
                FollowUpFields(draft.followUps, onChange = { draft = draft.copy(followUps = it) })
                RemindingStyleFields(draft.style, tones, onChange = { draft = draft.copy(style = it) })
                TimeWindowFields(draft.window, onChange = { draft = draft.copy(window = it) })
                if (routineId != null) LinkedNotes(notes, NoteLink.Routine(routineId), onOpen = onOpenNote)
            }
        }
    }

    if (confirmingDelete && routineId != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.routine_delete_title)) },
            text = { Text(stringResource(R.string.routine_delete_text, cleaned.name)) },
            confirmButton = {
                TextButton(
                    onClick = { closeWith { routines.delete(routineId) } },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private val DEFAULT_TIME: LocalTime = LocalTime.of(8, 0)

/** The problems shown in the fields above "Mehr Optionen"; all others are under it. */
private val UNFOLDED = setOf(
    DraftProblem.NameMissing,
    DraftProblem.NameTooLong,
    DraftProblem.TimesMissing,
    DraftProblem.TooManyTimes,
    DraftProblem.WeekdaysMissing,
    DraftProblem.IntervalOutOfRange,
    DraftProblem.EndDateTooEarly,
    DraftProblem.GoneBy,
    DraftProblem.ChecklistTooLong,
    DraftProblem.ChecklistItemTooLong,
    DraftProblem.ChecklistMinutesOutOfRange,
)

/** What under "Mehr Optionen" differs from a new routine, in the order of its fields. */
@Composable
private fun optionsSet(
    draft: RoutineDraft,
    places: Places,
    wishes: Wishes,
    languages: List<Language>,
    subjects: List<de.emilyshub.learning.Subject>,
): List<String> = listOfNotNull(
    stringResource(R.string.option_description).takeIf { InputText.isVisible(draft.description) },
    priorityOption(draft.priority),
    energyOption(draft.energy),
    tagsOption(draft.tagIds),
    placesOption(places, draft.placeIds),
    goalOption(wishes, draft.goalId),
    draft.coupledWith.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.option_coupled, it, it) },
    languages.find { it.id == draft.vocabularyLanguageId }?.let { stringResource(R.string.option_vocabulary, it.name) },
    subjects.find { it.id == draft.learningSubjectId }?.let { stringResource(R.string.option_learning, it.name) },
    stringResource(R.string.option_on_rest_days).takeIf { draft.onRestDays },
    draft.opensTracking?.let { stringResource(R.string.option_opens_tracking, stringResource(it.label)) },
    when {
        draft.followUps == FollowUps() -> null
        draft.followUps.count == 0 -> stringResource(R.string.option_follow_ups_never)
        else -> stringResource(R.string.option_follow_ups, draft.followUps.count, draft.followUps.everyMinutes)
    },
) + styleOptions(draft.style) + listOfNotNull(
    when {
        draft.window == TimeWindow() -> null
        draft.window.untilMidnight -> stringResource(R.string.option_window_until_midnight)
        else -> stringResource(R.string.option_window_hours, draft.window.hours)
    },
)
