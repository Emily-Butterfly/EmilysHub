package de.emilyshub.ui.wishes

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.routines.RoutineStatus
import de.emilyshub.routines.RoutineTarget
import de.emilyshub.tags.Tag
import de.emilyshub.tags.Tags
import de.emilyshub.todos.Todos
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.SectionTitle
import de.emilyshub.ui.fields.TagFilter
import de.emilyshub.ui.fields.treeIndent
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace
import de.emilyshub.wishes.Goal
import de.emilyshub.wishes.GoalCards
import de.emilyshub.wishes.GoalExam
import de.emilyshub.wishes.GoalRoutine
import de.emilyshub.wishes.GoalTodo
import de.emilyshub.wishes.WishStatus
import de.emilyshub.wishes.Wishes
import kotlinx.coroutines.flow.map

/**
 * The wishes not yet done (SPEC.md §6): those in progress, then the open ones, each with its period, tags, description
 * and progress; above them, once there are tags, the choice of one to show only the goals that have it, at any depth. A
 * goal with parts opens up to show them, indented below it: its subgoals, which open up in turn, its to-dos, ticked off
 * right there, its routines, with how far they have come towards what they aim at, and its exams, with their topics.
 * Nothing here reminds. Tapping a goal, a to-do or a routine opens it in its editor, an exam its language's topics;
 * "+" starts a new wish. Below them, the way to the review of the wishes come true, once there is one.
 */
@Composable
fun WishlistScreen(
    wishes: Wishes,
    todos: Todos,
    tags: Tags,
    tagFilter: Long?,
    onTagFilterChange: (Long?) -> Unit,
    contentPadding: PaddingValues,
    onOpen: (Long) -> Unit,
    onOpenTodo: (Long) -> Unit,
    onOpenRoutine: (Long) -> Unit,
    onOpenExam: (GoalExam) -> Unit,
    onOpenCards: (languageId: Long) -> Unit,
    onOpenLearningSubject: (subjectId: Long) -> Unit = {},
    onCreate: () -> Unit,
    onOpenReview: () -> Unit,
) {
    val current by remember(wishes) { wishes.current() }.collectAsState(initial = null)
    val fulfilledCount by remember(wishes) { wishes.fulfilled().map { it.size } }.collectAsState(initial = 0)
    val allTags by remember(tags) { tags.all() }.collectAsState(initial = emptyList())
    // One deleted meanwhile no longer filters.
    val filter = allTags.find { it.id == tagFilter }
    // The goals opened up, to show their parts.
    var opened by rememberSaveable { mutableStateOf(listOf<Long>()) }
    val scope = rememberCoroutineScope()

    /** The goal and, if opened up, its parts below it, each subgoal in turn the same way. */
    fun lines(goal: Goal, depth: Int): List<TreeLine> = listOf(TreeLine.OfGoal(goal, depth)) + if (goal.wish.id in opened) {
        goal.subgoals.flatMap { lines(it, depth + 1) } +
            goal.todos.map { TreeLine.OfTodo(it, depth + 1) } +
            goal.routines.map { TreeLine.OfRoutine(it, depth + 1) } +
            goal.exams.map { TreeLine.OfExam(it, depth + 1) } +
            listOfNotNull(
                goal.cards?.let { TreeLine.OfCards(it, depth + 1) },
                goal.learningExam?.let { TreeLine.OfLearningExam(it, depth + 1) },
                goal.learningCards?.let { TreeLine.OfLearningCards(it, depth + 1) },
            )
    } else {
        emptyList()
    }

    val list = current
    Box(Modifier.fillMaxSize()) {
        when {
            list == null -> Unit
            list.isEmpty() && fulfilledCount == 0 -> PlaceholderScreen(stringResource(R.string.wishes_empty), contentPadding)
            else -> LazyColumn(contentPadding = contentPadding.plusFabSpace()) {
                val shown = if (filter == null) list else wishes.withTag(list, filter.id)
                if (allTags.isNotEmpty()) {
                    item(key = "filter") { TagFilter(allTags, filter, onChoose = { onTagFilterChange(it?.id) }) }
                }
                if (filter != null && shown.isEmpty()) {
                    item(key = "none") {
                        Text(
                            text = stringResource(R.string.wishes_filter_empty, filter.name),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                shown.groupBy { it.wish.status }.forEach { (status, inStatus) ->
                    item(key = status.stored) {
                        Column(Modifier.padding(horizontal = 16.dp)) { SectionTitle(stringResource(status.label)) }
                    }
                    items(inStatus.flatMap { lines(it, depth = 0) }, key = TreeLine::key) { line ->
                        when (line) {
                            is TreeLine.OfGoal -> GoalRow(
                                goal = line.goal,
                                depth = line.depth,
                                tagNames = allTags.filter { it.id in line.goal.tagIds }.map(Tag::name),
                                opened = line.goal.wish.id in opened,
                                onToggle = {
                                    val id = line.goal.wish.id
                                    opened = if (id in opened) opened - id else opened + id
                                },
                                onClick = { onOpen(line.goal.wish.id) },
                            )
                            is TreeLine.OfTodo -> TodoPartRow(
                                todo = line.todo,
                                depth = line.depth,
                                onTick = { done ->
                                    scope.launchNow { if (done) todos.markDone(line.todo.id) else todos.reopen(line.todo.id) }
                                },
                                onClick = { onOpenTodo(line.todo.id) },
                            )
                            is TreeLine.OfRoutine ->
                                RoutinePartRow(line.routine, line.depth, onClick = { onOpenRoutine(line.routine.id) })
                            is TreeLine.OfExam -> ExamPartRow(line.exam, line.depth, onClick = { onOpenExam(line.exam) })
                            is TreeLine.OfCards -> CardsPartRow(line.cards, line.depth, onClick = { onOpenCards(line.cards.languageId) })
                            is TreeLine.OfLearningExam ->
                                LearningExamPartRow(line.exam, line.depth, onClick = { onOpenLearningSubject(line.exam.subjectId) })
                            is TreeLine.OfLearningCards ->
                                LearningCardsPartRow(line.cards, line.depth, onClick = { onOpenLearningSubject(line.cards.subjectId) })
                        }
                    }
                }
                if (fulfilledCount > 0) {
                    item(key = "review") {
                        TextButton(onClick = onOpenReview, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(stringResource(R.string.wishes_review_open, fulfilledCount))
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onCreate,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(contentPadding)
                .padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.wish_create))
        }
    }
}

/** A line of the tree: a goal, or a to-do or routine that is part of one, at its depth. */
private sealed interface TreeLine {
    val key: String

    data class OfGoal(val goal: Goal, val depth: Int) : TreeLine {
        override val key get() = "goal ${goal.wish.id}"
    }

    data class OfTodo(val todo: GoalTodo, val depth: Int) : TreeLine {
        override val key get() = "todo ${todo.id}"
    }

    data class OfRoutine(val routine: GoalRoutine, val depth: Int) : TreeLine {
        override val key get() = "routine ${routine.id}"
    }

    data class OfExam(val exam: GoalExam, val depth: Int) : TreeLine {
        override val key get() = "exam ${exam.id}"
    }

    data class OfCards(val cards: GoalCards, val depth: Int) : TreeLine {
        override val key get() = "cards ${cards.goalId}"
    }

    data class OfLearningExam(val exam: de.emilyshub.wishes.GoalLearningExam, val depth: Int) : TreeLine {
        override val key get() = "learning_exam ${exam.goalId}_${exam.id}"
    }

    data class OfLearningCards(val cards: de.emilyshub.wishes.GoalLearningCards, val depth: Int) : TreeLine {
        override val key get() = "learning_cards ${cards.goalId}"
    }
}

/**
 * A goal with when, in the user's words, its tags, description and progress, or that it is done; one with parts opens
 * up and closes again by its arrow.
 */
@Composable
private fun GoalRow(goal: Goal, depth: Int, tagNames: List<String>, opened: Boolean, onToggle: () -> Unit, onClick: () -> Unit) {
    val wish = goal.wish
    ListItem(
        headlineContent = { Text(wish.title) },
        supportingContent = {
            Column {
                if (wish.period.isNotEmpty()) Text(wish.period)
                if (tagNames.isNotEmpty()) Text(tagNames.joinToString(" · "))
                if (wish.description.isNotEmpty()) Text(wish.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                when {
                    wish.status == WishStatus.Done -> Text(stringResource(R.string.wish_status_done))
                    goal.hasCountingParts || wish.manualProgress != null -> Text(stringResource(R.string.goal_progress, goal.percent))
                }
            }
        },
        trailingContent = if (goal.hasParts) {
            {
                val action = stringResource(if (opened) R.string.goal_close else R.string.goal_open, wish.title)
                IconButton(onClick = onToggle, modifier = Modifier.semantics { contentDescription = action }) {
                    Icon(if (opened) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
            }
        } else {
            null
        },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

/** A to-do that is part of a goal, with a box to tick it off right here, or to open it again. */
@Composable
private fun TodoPartRow(todo: GoalTodo, depth: Int, onTick: (Boolean) -> Unit, onClick: () -> Unit) {
    val action = stringResource(if (todo.done) R.string.goal_todo_reopen else R.string.todo_tick, todo.title)
    ListItem(
        leadingContent = {
            Checkbox(checked = todo.done, onCheckedChange = onTick, modifier = Modifier.semantics { contentDescription = action })
        },
        headlineContent = { Text(todo.title) },
        supportingContent = { Text(stringResource(R.string.goal_todo)) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

/**
 * A routine that is part of a goal, and how far it has come towards what it aims at, or that it has reached it; without
 * a target, only that it is a routine.
 */
@Composable
private fun RoutinePartRow(routine: GoalRoutine, depth: Int, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(Icons.Filled.Refresh, contentDescription = null) },
        headlineContent = { Text(routine.name) },
        supportingContent = { Text(routineProgressText(routine)) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

/**
 * An exam of Sprachen that is part of a goal (SPEC.md §15), on a line of its own: "Prüfung: Arabisch A2 · 18 von 30
 * Themen", or that it is taken; tapped, its topics.
 */
@Composable
private fun ExamPartRow(exam: GoalExam, depth: Int, onClick: () -> Unit) {
    val state = if (exam.taken) {
        stringResource(R.string.goal_exam_taken)
    } else {
        stringResource(R.string.goal_exam_topics, exam.ticked, exam.topics)
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.goal_exam, exam.title, state)) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

/**
 * A goal's Karten-Ziel (SPEC.md §15; #106), on a line of its own: "Karten: Arabisch · 412 von 1 000", the sure cards
 * of those it asks for; tapped, the tab Karten of its language.
 */
@Composable
private fun CardsPartRow(cards: GoalCards, depth: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.goal_cards_line, cards.language, grouped(cards.sure), grouped(cards.count))) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

@Composable
private fun LearningExamPartRow(exam: de.emilyshub.wishes.GoalLearningExam, depth: Int, onClick: () -> Unit) {
    val state = if (exam.taken) {
        stringResource(R.string.goal_exam_taken)
    } else {
        stringResource(R.string.goal_exam_topics, exam.ticked, exam.topics)
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.goal_exam, exam.title, state)) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

@Composable
private fun LearningCardsPartRow(cards: de.emilyshub.wishes.GoalLearningCards, depth: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(stringResource(R.string.goal_learning_cards_line, cards.subject, grouped(cards.sure), grouped(cards.count)))
        },
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = treeIndent(depth, INDENT)),
    )
}

/** [number] with its thousands set apart by a narrow space, as in "1 000". */
private fun grouped(number: Int): String = number.toString().reversed().chunked(3).joinToString("\u202F").reversed()

/**
 * "Routine · 12 von 30 Tagen am Stück", "Routine · Pausiert · Erreicht: 100 Mal erledigt", or "Routine" for one without
 * a target.
 */
@Composable
private fun routineProgressText(routine: GoalRoutine): String {
    val target = routine.target
    val soFar = routine.soFar ?: 0
    val progress = when {
        target == null -> null
        routine.reached && target is RoutineTarget.Streak -> stringResource(R.string.goal_routine_streak_reached, target.count)
        routine.reached -> stringResource(R.string.goal_routine_times_done_reached, target.count)
        target is RoutineTarget.Streak -> stringResource(R.string.goal_routine_streak, soFar, target.count)
        else -> stringResource(R.string.goal_routine_times_done, soFar, target.count)
    }
    val status = when (routine.status) {
        RoutineStatus.Active -> null
        RoutineStatus.Paused -> stringResource(R.string.routine_paused)
        RoutineStatus.Archived -> stringResource(R.string.statistics_archived)
    }
    return listOfNotNull(stringResource(R.string.goal_routine), status, progress).joinToString(" · ")
}

private val INDENT = 24.dp

/** "Offen", "In Arbeit", "Erledigt", as the editor offers them and the list heads them. */
internal val WishStatus.label: Int
    @StringRes get() = when (this) {
        WishStatus.Open -> R.string.wish_status_open
        WishStatus.InProgress -> R.string.wish_status_in_progress
        WishStatus.Done -> R.string.wish_status_done
    }
