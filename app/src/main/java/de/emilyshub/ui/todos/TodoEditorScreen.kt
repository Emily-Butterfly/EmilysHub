package de.emilyshub.ui.todos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.inbox.DueInText
import de.emilyshub.inbox.FoundDue
import de.emilyshub.inbox.Inbox
import de.emilyshub.inbox.Sorting
import de.emilyshub.notes.NoteLink
import de.emilyshub.notes.Notes
import de.emilyshub.places.Places
import de.emilyshub.reminders.ToneCollection
import de.emilyshub.tags.Tags
import de.emilyshub.todos.Due
import de.emilyshub.todos.TodoDraft
import de.emilyshub.todos.TodoEditing
import de.emilyshub.todos.TodoProblem
import de.emilyshub.todos.Todos
import de.emilyshub.ui.SectionTitle
import de.emilyshub.ui.clockTime
import de.emilyshub.ui.dateLine
import de.emilyshub.ui.differsAsSaved
import de.emilyshub.ui.fields.ChecklistFields
import de.emilyshub.ui.fields.DateDialog
import de.emilyshub.ui.fields.DateValue
import de.emilyshub.ui.fields.EndFields
import de.emilyshub.ui.fields.EnergyField
import de.emilyshub.ui.fields.GoalField
import de.emilyshub.ui.fields.LabelledValue
import de.emilyshub.ui.fields.LengthHint
import de.emilyshub.ui.fields.MoreOptions
import de.emilyshub.ui.fields.PlacesField
import de.emilyshub.ui.fields.PriorityField
import de.emilyshub.ui.fields.SaveBar
import de.emilyshub.ui.fields.TagsField
import de.emilyshub.ui.fields.TimeDialog
import de.emilyshub.ui.fields.checklistOption
import de.emilyshub.ui.fields.energyOption
import de.emilyshub.ui.fields.goalOption
import de.emilyshub.ui.fields.placesOption
import de.emilyshub.ui.fields.priorityOption
import de.emilyshub.ui.fields.rememberFirstField
import de.emilyshub.ui.fields.styleOptions
import de.emilyshub.ui.fields.tagsOption
import de.emilyshub.ui.notes.LinkedNotes
import de.emilyshub.ui.rememberClosing
import de.emilyshub.ui.rememberLeaving
import de.emilyshub.ui.reminders.RemindingStyleFields
import de.emilyshub.wishes.Wishes
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Which to-do the editor shows. Serializable, so that the open editor survives rotation and the lock. */
sealed interface TodoEditorTarget : Serializable {
    data object New : TodoEditorTarget

    /** A new one, of an entry of the inbox sorted in (SPEC.md §16), which leaves the inbox once this is saved. */
    data class FromInbox(val sorting: Sorting) : TodoEditorTarget

    data class Edit(val todoId: Long) : TodoEditorTarget
}

/**
 * Creates or changes a to-do with its title, description, due, how it comes again once due, places, priority, checklist,
 * tags and the goal it is part of (SPEC.md §5, §6), or deletes it. Leaving with changes asks whether to save them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoEditorScreen(
    todos: Todos,
    day: Day,
    wishes: Wishes,
    tags: Tags,
    places: Places,
    notes: Notes,
    inbox: Inbox,
    target: TodoEditorTarget,
    tones: ToneCollection,
    onClose: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewPlace: () -> Unit,
) {
    val todoId = (target as? TodoEditorTarget.Edit)?.todoId
    val sorting = (target as? TodoEditorTarget.FromInbox)?.sorting
    // What is edited, as it was saved: known at once for a new one, read first for one saved.
    var editing by rememberSaveable { mutableStateOf(if (todoId == null) TodoEditing.New else null) }
    // Sorted in from the Eingang, a date and time in its first line are its due, out of its title (#171).
    val found by rememberSaveable { mutableStateOf(sorting?.let { DueInText.find(it.title, day.today()) }) }
    var draft by rememberSaveable {
        mutableStateOf(
            TodoDraft(
                title = found?.title ?: sorting?.title.orEmpty(),
                description = sorting?.rest.orEmpty(),
                due = found?.due ?: Due.None,
                overWeekend = found?.overWeekend == true,
            ),
        )
    }
    // The form as a new one starts out, to tell whether anything was typed.
    val fresh = rememberSaveable { draft }
    // Chosen here, a recurrence follows the day the to-do is due; one saved keeps its day when the to-do is put off.
    var recurrenceChosen by rememberSaveable { mutableStateOf(false) }
    // Only after a first try to save, so that a fresh form does not start out in red.
    var showMissingTitle by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    // Folded also for one saved, so that the editor always looks the same; its summary names what is set.
    var moreOptions by rememberSaveable { mutableStateOf(false) }

    val opened = editing
    if (opened == null) {
        LaunchedEffect(todoId) {
            val saved = todos.editing(checkNotNull(todoId))
            if (saved == null) {
                onClose()
            } else {
                draft = checkNotNull(saved.original)
                editing = saved
            }
        }
        return
    }
    // Which of its series it is, as the end tells how many are left.
    val seriesNumber = opened.seriesNumber

    val problems = draft.problems
    val cleaned = draft.cleaned()
    val closeWith = rememberClosing(onClose)
    val firstField = rememberFirstField(new = todoId == null)
    val save = {
        if (problems.isNotEmpty()) {
            showMissingTitle = true
            // A problem in what is folded away unfolds it, to be seen.
            if (problems.any { it !in UNFOLDED }) moreOptions = true
            firstField.saveFailed(atField = TodoProblem.TitleMissing in problems || TodoProblem.TitleTooLong in problems)
        } else {
            val saved = draft
            closeWith {
                // An entry of the inbox sorted in leaves it now, not before.
                if (todos.save(opened, saved) is Saving.Saved && sorting != null) inbox.sortedOut(sorting.entryId)
            }
        }
    }
    val leave = rememberLeaving(
        closing = closeWith,
        changed = { differsAsSaved(draft, opened.original ?: fresh, TodoDraft::cleaned) },
        onSave = save,
        onDiscard = onClose,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (todoId == null) R.string.todo_new else R.string.todo_edit),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (todoId != null) {
                        IconButton(onClick = { confirmingDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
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
            val titleMissing = showMissingTitle && TodoProblem.TitleMissing in problems
            OutlinedTextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it) },
                label = { Text(stringResource(R.string.todo_title)) },
                singleLine = true,
                // A new one needs no more than its title: "Fertig" saves it (SPEC.md §8).
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (todoId == null) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
                isError = TodoProblem.TitleTooLong in problems || titleMissing,
                supportingText = {
                    when {
                        titleMissing -> Text(stringResource(R.string.todo_title_missing))
                        else -> LengthHint(InputText.lengthOf(cleaned.title), TodoDraft.TITLE_MAX)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(firstField.requester),
            )
            // What was found in the Eingang entry, while it is still the due (#171).
            found?.takeIf { it.due == draft.due }?.let { Text(foundText(it), style = MaterialTheme.typography.bodyMedium) }
            DueFields(
                due = draft.due,
                today = day.today(),
                start = todos.nextFullHour(),
                // Another day, chosen here, is no longer over the weekend, as in the menu (SPEC.md §1).
                onChange = { draft = draft.dueOn(it, recurrenceFollows = recurrenceChosen).copy(overWeekend = false) },
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { draft = draft.copy(description = it) },
                label = { Text(stringResource(R.string.todo_description)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                isError = TodoProblem.DescriptionTooLong in problems,
                supportingText = { LengthHint(InputText.lengthOf(cleaned.description), TodoDraft.DESCRIPTION_MAX) },
                modifier = Modifier.fillMaxWidth(),
            )
            MoreOptions(
                expanded = moreOptions,
                onExpandedChange = { moreOptions = it },
                summary = optionsSet(cleaned, places, wishes),
                available = stringResource(R.string.more_options_todo),
            ) {
                draft.due.date?.let { dueDay ->
                    ShowBeforeFields(draft.showsDaysBefore, onChange = { draft = draft.copy(showsDaysBefore = it) })
                    RecurrenceFields(
                        recurrence = draft.recurrence,
                        due = dueDay,
                        onChange = {
                            draft = draft.copy(recurrence = it)
                            recurrenceChosen = true
                        },
                    )
                    if (draft.recurrence != null) {
                        EndFields(
                            draft.end,
                            earliest = dueDay,
                            tooEarly = TodoProblem.EndDateTooEarly in problems,
                            seriesNumber = seriesNumber,
                            onChange = { draft = draft.copy(end = it) },
                        )
                    }
                }
                WakeFields(
                    wake = cleaned.wake,
                    due = draft.due,
                    today = day.today(),
                    start = todos.nextFullHour(),
                    past = cleaned.wake?.let { todos.isPast(it, cleaned.due) } == true,
                    onChange = { draft = draft.copy(wake = it) },
                )
                PlacesField(
                    places = places,
                    selected = draft.placeIds,
                    hintNone = R.string.todo_places_none,
                    hintChosen = R.string.todo_places_chosen,
                    onChange = { draft = draft.copy(placeIds = it) },
                    onNewPlace = onNewPlace,
                )
                RemindingStyleFields(
                    style = draft.style,
                    tones = tones,
                    onChange = { draft = draft.copy(style = it) },
                    // Without a time, a full-screen alarm comes only on arrival at a place (SPEC.md §5).
                    fullScreenNote = stringResource(R.string.todo_full_screen_no_time)
                        .takeIf { draft.due !is Due.At && cleaned.wake == null },
                )
                PriorityField(draft.priority, onChange = { draft = draft.copy(priority = it) })
                EnergyField(draft.energy, onChange = { draft = draft.copy(energy = it) })
                ChecklistFields(draft.checklist, onChange = { draft = draft.copy(checklist = it) })
                TagsField(tags, draft.tagIds, onChange = { draft = draft.copy(tagIds = it) })
                GoalField(
                    wishes = wishes,
                    selected = draft.goalId,
                    label = R.string.goal_field,
                    none = R.string.goal_field_none,
                    onChange = { draft = draft.copy(goalId = it) },
                )
                if (todoId != null) LinkedNotes(notes, NoteLink.Todo(todoId), onOpen = onOpenNote)
            }
        }
    }

    if (confirmingDelete && todoId != null) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.todo_delete_title)) },
            text = { Text(stringResource(R.string.todo_delete_text, cleaned.title)) },
            confirmButton = {
                TextButton(onClick = { closeWith { todos.delete(todoId) } }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** The problems shown in the fields above "Mehr Optionen"; all others are under it. */
private val UNFOLDED = setOf(TodoProblem.TitleMissing, TodoProblem.TitleTooLong, TodoProblem.DescriptionTooLong)

/** What under "Mehr Optionen" differs from a new to-do, in the order of its fields. */
@Composable
private fun optionsSet(draft: TodoDraft, places: Places, wishes: Wishes): List<String> = listOfNotNull(
    draft.showsDaysBefore?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.option_shows_before, it, it) },
    stringResource(R.string.option_recurrence).takeIf { draft.recurrence != null },
    stringResource(R.string.option_wake).takeIf { draft.wake != null },
    placesOption(places, draft.placeIds),
) + styleOptions(draft.style) + listOfNotNull(
    priorityOption(draft.priority),
    energyOption(draft.energy),
    checklistOption(draft.checklist.size),
    tagsOption(draft.tagIds),
    goalOption(wishes, draft.goalId),
)

/** Which of [Due] the editor offers, in its order. */
private enum class DueKind { None, On, At }

/**
 * Whenever, on a day, or on a day at a time (SPEC.md §5). A day starts out [today], a day with a time at the [start];
 * switching back and forth keeps the day and time chosen.
 */
@Composable
private fun DueFields(due: Due, today: LocalDate, start: LocalDateTime, onChange: (Due) -> Unit) {
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    // What was chosen last, also while due whenever.
    var chosenDate by rememberSaveable { mutableStateOf(due.date) }
    var chosenTime by rememberSaveable { mutableStateOf((due as? Due.At)?.time) }
    val change = { changed: Due ->
        changed.date?.let { chosenDate = it }
        (changed as? Due.At)?.let { chosenTime = it.time }
        onChange(changed)
    }
    val date = due.date
    val kind = when (due) {
        Due.None -> DueKind.None
        is Due.On -> DueKind.On
        is Due.At -> DueKind.At
    }
    Column {
        SectionTitle(stringResource(R.string.todo_due))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            DueKind.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = kind == choice,
                    onClick = {
                        change(
                            when (choice) {
                                DueKind.None -> Due.None
                                DueKind.On -> Due.On(chosenDate ?: today)
                                DueKind.At -> Due.At(chosenDate ?: start.toLocalDate(), chosenTime ?: start.toLocalTime())
                            },
                        )
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, DueKind.entries.size),
                    label = {
                        Text(
                            stringResource(
                                when (choice) {
                                    DueKind.None -> R.string.todo_due_none
                                    DueKind.On -> R.string.todo_due_on
                                    DueKind.At -> R.string.todo_due_at
                                },
                            ),
                        )
                    },
                )
            }
        }
        if (date != null) DateValue(stringResource(R.string.todo_due_date), date, onClick = { choosingDate = true })
        if (due is Due.At) {
            LabelledValue(
                label = stringResource(R.string.todo_due_time),
                value = due.time.clockTime(),
                modifier = Modifier.clickable(
                    onClickLabel = stringResource(R.string.field_time_change),
                    role = Role.Button,
                    onClick = { choosingTime = true },
                ),
            )
        }
    }

    if (choosingDate && date != null) {
        DateDialog(
            initial = date,
            earliest = null,
            onConfirm = { picked ->
                choosingDate = false
                change(if (due is Due.At) due.copy(date = picked) else Due.On(picked))
            },
            onDismiss = { choosingDate = false },
        )
    }
    if (choosingTime && due is Due.At) {
        TimeDialog(
            initial = due.time,
            onConfirm = { picked ->
                choosingTime = false
                change(due.copy(time = picked))
            },
            onDismiss = { choosingTime = false },
        )
    }
}

/** "Erkannt: Do., 3. Dez., 15:00", over a weekend to its Sunday (#171). */
@Composable
private fun foundText(found: FoundDue): String {
    val date = checkNotNull(found.due.date)
    val day = if (found.overWeekend) stringResource(R.string.todo_found_weekend, date.dateLine(), date.plusDays(1).dateLine()) else date.dateLine()
    val due = (found.due as? Due.At)?.let { stringResource(R.string.todo_found_time, day, it.time.clockTime()) } ?: day
    return stringResource(R.string.todo_found, due)
}
