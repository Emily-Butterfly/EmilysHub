package de.emilyshub.ui.wishes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.languages.Languages
import de.emilyshub.notes.NoteLink
import de.emilyshub.notes.Notes
import de.emilyshub.tags.Tags
import de.emilyshub.todos.Todos
import de.emilyshub.ui.SectionTitle
import de.emilyshub.ui.differsAsSaved
import de.emilyshub.ui.fields.DateDialog
import de.emilyshub.ui.fields.DateValue
import de.emilyshub.ui.fields.GoalField
import de.emilyshub.ui.fields.LabelledValue
import de.emilyshub.ui.fields.LengthHint
import de.emilyshub.ui.fields.SaveBar
import de.emilyshub.ui.fields.TagsField
import de.emilyshub.ui.fields.rememberFirstField
import de.emilyshub.ui.languages.CardGoalField
import de.emilyshub.ui.languages.rememberOfferedLanguages
import de.emilyshub.ui.notes.LinkedNotes
import de.emilyshub.ui.rememberClosing
import de.emilyshub.ui.rememberLeaving
import de.emilyshub.ui.rememberToday
import de.emilyshub.wishes.Goal
import de.emilyshub.wishes.WishDraft
import de.emilyshub.wishes.WishEditing
import de.emilyshub.wishes.WishProblem
import de.emilyshub.wishes.WishStatus
import de.emilyshub.wishes.Wishes
import kotlinx.coroutines.flow.flowOf
import java.io.Serializable
import java.time.LocalDate
import kotlin.math.roundToInt

/** Which wish the editor shows. Serializable, so that the open editor survives rotation and the lock. */
sealed interface WishEditorTarget : Serializable {
    /** A new wish, or a new subgoal of the goal [parentId]. */
    data class New(val parentId: Long? = null) : WishEditorTarget

    data class Edit(val wishId: Long) : WishEditorTarget
}

/**
 * Creates or changes a wish with its title, description, period, status, tags, the goal it is part of and its progress
 * (SPEC.md §6), or deletes it: one with subgoals with them, or with its parts moved up a level, as the user chooses.
 * Done, it came true today unless another day gone by is chosen. A wish saved can have a subgoal added, [onOpenWish], or
 * be made into a to-do hanging under it with a tap, [onOpenTodo]; both save it first. Leaving with changes asks whether to
 * save them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishEditorScreen(
    wishes: Wishes,
    day: Day,
    todos: Todos,
    tags: Tags,
    notes: Notes,
    languages: Languages,
    learning: de.emilyshub.learning.Learning,
    target: WishEditorTarget,
    onClose: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenWish: (WishEditorTarget) -> Unit,
    onOpenTodo: (Long) -> Unit,
) {
    val wishId = (target as? WishEditorTarget.Edit)?.wishId
    val parentId = (target as? WishEditorTarget.New)?.parentId
    // What is edited, as it was saved: known at once for a new one, read first for one saved.
    var editing by rememberSaveable { mutableStateOf(if (wishId == null) WishEditing.New else null) }
    var draft by rememberSaveable { mutableStateOf(WishDraft(title = "", parentId = parentId)) }
    // The form as a new one starts out, to tell whether anything was typed.
    val fresh = rememberSaveable { draft }
    // Only after a first try to save, so that a fresh form does not start out in red.
    var showMissingTitle by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    // As saved, with its parts.
    val goal by remember(wishes, wishId) { wishId?.let(wishes::goal) ?: flowOf(null) }.collectAsState(initial = null)

    val opened = editing
    if (opened == null) {
        LaunchedEffect(wishId) {
            val saved = wishes.editing(checkNotNull(wishId))
            if (saved == null) {
                onClose()
            } else {
                draft = checkNotNull(saved.original)
                editing = saved
            }
        }
        return
    }

    val problems = draft.problems
    val cleaned = draft.cleaned()
    val closeWith = rememberClosing(onClose)
    val firstField = rememberFirstField(new = wishId == null)
    val save = {
        if (problems.isNotEmpty()) {
            showMissingTitle = true
            firstField.saveFailed(atField = WishProblem.TitleMissing in problems || WishProblem.TitleTooLong in problems)
        } else {
            val saved = draft
            closeWith { wishes.save(opened, saved) }
        }
    }
    val leave = rememberLeaving(
        closing = closeWith,
        changed = { differsAsSaved(draft, opened.original ?: fresh, WishDraft::cleaned) },
        onSave = save,
        onDiscard = onClose,
    )

    /** Saves the wish, if it can be, and then goes on with [next], which leaves the editor. */
    fun saveAndThen(next: suspend (wishId: Long) -> Unit) {
        if (wishId == null) return
        if (problems.isNotEmpty()) {
            showMissingTitle = true
            return
        }
        val saved = draft
        closeWith.leaveThrough {
            val saving = wishes.save(opened, saved)
            if (saving is Saving.Saved) next(saving.id) else closeWith.reopen()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                wishId != null -> R.string.wish_edit
                                parentId != null -> R.string.wish_subgoal_new
                                else -> R.string.wish_new
                            },
                        ),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (wishId != null) {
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
            val titleMissing = showMissingTitle && WishProblem.TitleMissing in problems
            OutlinedTextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it) },
                label = { Text(stringResource(R.string.wish_title)) },
                singleLine = true,
                // A new one needs no more than its title: "Fertig" saves it (SPEC.md §8).
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (wishId == null) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
                isError = WishProblem.TitleTooLong in problems || titleMissing,
                supportingText = {
                    when {
                        titleMissing -> Text(stringResource(R.string.wish_title_missing))
                        else -> LengthHint(InputText.lengthOf(cleaned.title), WishDraft.TITLE_MAX)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(firstField.requester),
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { draft = draft.copy(description = it) },
                label = { Text(stringResource(R.string.wish_description)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                isError = WishProblem.DescriptionTooLong in problems,
                supportingText = { LengthHint(InputText.lengthOf(cleaned.description), WishDraft.DESCRIPTION_MAX) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.period,
                onValueChange = { draft = draft.copy(period = it) },
                label = { Text(stringResource(R.string.wish_period)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                isError = WishProblem.PeriodTooLong in problems,
                supportingText = {
                    if (WishProblem.PeriodTooLong in problems) {
                        LengthHint(InputText.lengthOf(cleaned.period), WishDraft.PERIOD_MAX)
                    } else {
                        Text(stringResource(R.string.wish_period_hint))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            val today = rememberToday(day)
            StatusField(
                status = draft.status,
                doneOn = draft.copy(status = WishStatus.Done).cameTrueOn(today) ?: today,
                today = today,
                onChange = { status, doneOn -> draft = draft.copy(status = status, doneOn = doneOn) },
            )
            TagsField(tags, draft.tagIds, onChange = { draft = draft.copy(tagIds = it) })
            GoalField(
                wishes = wishes,
                selected = draft.parentId,
                label = R.string.wish_parent,
                none = R.string.wish_parent_none,
                onChange = { draft = draft.copy(parentId = it) },
                excluding = wishId,
            )
            ProgressField(
                goal = goal,
                status = draft.status,
                manual = draft.manualProgress,
                onChange = { draft = draft.copy(manualProgress = it) },
            )
            CardGoalField(
                offered = rememberOfferedLanguages(languages),
                language = draft.cardLanguageId,
                count = draft.cardCount,
                invalid = WishProblem.CardCountOutOfRange in problems && (draft.cardCount.isNotBlank() || showMissingTitle),
                onLanguageChange = { draft = draft.copy(cardLanguageId = it) },
                onCountChange = { draft = draft.copy(cardCount = it) },
            )
            de.emilyshub.ui.learning.LearningExamGoalField(
                offered = de.emilyshub.ui.learning.rememberOfferedLearningExams(learning),
                selectedExamId = draft.learningExamId,
                onChange = { draft = draft.copy(learningExamId = it) },
            )
            de.emilyshub.ui.learning.LearningCardsGoalField(
                offered = de.emilyshub.ui.learning.rememberOfferedSubjects(learning),
                subjectId = draft.learningCardsSubjectId,
                count = draft.learningCardsCount,
                invalid = WishProblem.LearningCardCountOutOfRange in problems &&
                    (draft.learningCardsCount.isNotBlank() || showMissingTitle),
                onSubjectChange = { draft = draft.copy(learningCardsSubjectId = it) },
                onCountChange = { draft = draft.copy(learningCardsCount = it) },
            )
            if (wishId != null) {
                LinkedNotes(notes, NoteLink.Goal(wishId), onOpen = onOpenNote)
                OutlinedButton(onClick = { saveAndThen { onOpenWish(WishEditorTarget.New(parentId = it)) } }) {
                    Text(stringResource(R.string.wish_add_subgoal))
                }
                OutlinedButton(onClick = { saveAndThen { todos.ofGoal(it)?.let(onOpenTodo) } }) {
                    Text(stringResource(R.string.wish_to_todo))
                }
            }
        }
    }

    if (confirmingDelete && wishId != null) {
        val withSubgoals = goal?.subgoals?.isNotEmpty() == true
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.wish_delete_title)) },
            text = {
                Text(stringResource(if (withSubgoals) R.string.wish_delete_parts_text else R.string.wish_delete_text, cleaned.title))
            },
            confirmButton = {
                Row {
                    if (withSubgoals) {
                        TextButton(onClick = { closeWith { wishes.delete(wishId) } }) {
                            Text(stringResource(R.string.wish_delete_with_subgoals))
                        }
                    }
                    TextButton(onClick = { closeWith { wishes.deleteMovingPartsUp(wishId) } }) {
                        Text(stringResource(if (withSubgoals) R.string.wish_delete_moving_up else R.string.delete))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/**
 * How far the wish has come (SPEC.md §6): worked out from the parts of its [goal] as saved, none for one new, or set by
 * hand in steps of 5 % until reset; all of it once done.
 */
@Composable
private fun ProgressField(goal: Goal?, status: WishStatus, manual: Int?, onChange: (Int?) -> Unit) {
    val automatic = goal?.automaticPercent ?: 0
    Column {
        SectionTitle(stringResource(R.string.wish_progress))
        when {
            status == WishStatus.Done -> ProgressValue(FULL, R.string.wish_status_done)
            manual != null -> {
                ProgressValue(manual, R.string.wish_progress_manual)
                val label = stringResource(R.string.wish_progress)
                Slider(
                    value = manual.toFloat(),
                    onValueChange = { onChange((it / STEP).roundToInt() * STEP) },
                    valueRange = 0f..FULL.toFloat(),
                    steps = FULL / STEP - 1,
                    modifier = Modifier.semantics { contentDescription = label },
                )
                TextButton(onClick = { onChange(null) }) {
                    Text(
                        if (goal?.hasCountingParts == true) {
                            stringResource(R.string.wish_progress_reset_to, automatic)
                        } else {
                            stringResource(R.string.wish_progress_reset)
                        },
                    )
                }
            }
            else -> {
                val source = if (goal?.hasCountingParts == true) R.string.wish_progress_automatic else R.string.wish_progress_no_parts
                ProgressValue(automatic, source)
                TextButton(onClick = { onChange(automatic) }) { Text(stringResource(R.string.wish_progress_set)) }
            }
        }
    }
}

/** "40 %" and where it comes from, as [source] says. */
@Composable
private fun ProgressValue(percent: Int, @StringRes source: Int) {
    LabelledValue(stringResource(source), stringResource(R.string.statistics_percent, percent))
}

private const val FULL = WishDraft.PROGRESS_MAX
private const val STEP = 5

/**
 * Open, in progress or done (SPEC.md §6); done, on the day it came true, [doneOn], which can be any day up to [today].
 * The day is kept while switching back and forth, until saved.
 */
@Composable
private fun StatusField(status: WishStatus, doneOn: LocalDate, today: LocalDate, onChange: (WishStatus, LocalDate) -> Unit) {
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    Column {
        SectionTitle(stringResource(R.string.wish_status))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            WishStatus.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = status == choice,
                    onClick = { onChange(choice, doneOn) },
                    shape = SegmentedButtonDefaults.itemShape(index, WishStatus.entries.size),
                    label = { Text(stringResource(choice.label)) },
                )
            }
        }
        if (status == WishStatus.Done) DateValue(stringResource(R.string.wish_done_on), doneOn, onClick = { choosingDate = true })
    }

    if (choosingDate) {
        DateDialog(
            initial = doneOn,
            latest = today,
            onConfirm = { picked ->
                choosingDate = false
                onChange(status, picked)
            },
            onDismiss = { choosingDate = false },
        )
    }
}
