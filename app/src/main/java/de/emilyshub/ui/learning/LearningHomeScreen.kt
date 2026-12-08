package de.emilyshub.ui.learning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.learning.Learning
import de.emilyshub.learning.SubjectSaveResult
import de.emilyshub.learning.SubjectWorkload
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.learningcore.SMALL_ROUND_SIZE
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Top-bar menu for **Lernen** under Sonstiges (#197, #198, #199): opens subject management, **Schlagwörter**
 * management, and the overall Lernen daily limit after a break (strictly separate from Sprachen).
 */
@Composable
fun LearningMenu(
    learning: Learning,
    onManageSubjects: () -> Unit,
    onManageKeywords: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var settingLimit by rememberSaveable { mutableStateOf(false) }
    val overall by remember(learning) { learning.observeOverallLimit() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.learning_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.learning_subjects_manage)) },
                onClick = {
                    expanded = false
                    onManageSubjects()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.learning_keywords_manage)) },
                onClick = {
                    expanded = false
                    onManageKeywords()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        overall?.let { stringResource(R.string.learning_limit_overall_value, it) }
                            ?: stringResource(R.string.learning_limit_overall_none_value),
                    )
                },
                onClick = {
                    expanded = false
                    settingLimit = true
                },
            )
        }
    }
    if (settingLimit) {
        LearningLimitDialog(
            title = R.string.learning_limit_overall,
            text = R.string.learning_limit_overall_text,
            current = overall,
            range = de.emilyshub.learning.LearningDailyLimits.OVERALL,
            onConfirm = { limit ->
                settingLimit = false
                scope.launchNow { learning.setOverallLimit(limit) }
            },
            onDismiss = { settingLimit = false },
        )
    }
}

/**
 * Start page of **Lernen** under Sonstiges (CONTEXT.md; #197, #198):
 * shows each active **Fach** with today's due and new Teilfragen separately and direct "Üben" / "5 Teilfragen" /
 * "Nicht gewusste üben" actions, plus cross-subject **Schlagwörter** when present. Archived subjects are excluded.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalLayoutApi::class)
@Composable
fun LearningHomeScreen(
    learning: Learning,
    day: Day,
    contentPadding: PaddingValues,
    onOpenSubject: (Long) -> Unit,
    onPractice: (Long, RoundOptions) -> Unit,
    onPractiseMissed: (Long) -> Unit,
    onPractiseKeyword: (Long) -> Unit,
) {
    val workloads by remember(learning, day) {
        day.dates().flatMapLatest(learning::observeHomeWorkloads)
    }.collectAsState(initial = null)
    val keywords by remember(learning) { learning.observeKeywords() }.collectAsState(initial = emptyList())
    var createOpen by rememberSaveable { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        val list = workloads
        when {
            list == null -> Unit
            list.isEmpty() -> PlaceholderScreen(stringResource(R.string.learning_empty), PaddingValues())
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp).plusFabSpace(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.subject.id }) { workload ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSubject(workload.subject.id) },
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = workload.subject.name,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            SubjectWorkloadLine(
                                workload = workload,
                                onPractice = { onPractice(workload.subject.id, RoundOptions.Default) },
                                onSmallRound = { onPractice(workload.subject.id, RoundOptions.Small) },
                                onPractiseMissed = { onPractiseMissed(workload.subject.id) },
                            )
                        }
                    }
                }
                if (keywords.isNotEmpty()) {
                    item(key = "keywords") {
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.learning_keywords_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.semantics { heading() },
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    keywords.forEach { kw ->
                                        OutlinedButton(onClick = { onPractiseKeyword(kw.id) }) {
                                            Text(kw.name)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { createOpen = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.learning_subject_create))
        }
    }

    if (createOpen) {
        SubjectNameDialog(
            title = stringResource(R.string.learning_subject_create),
            initialName = "",
            onDismiss = { createOpen = false },
            onConfirm = { name -> learning.createSubject(name) },
            onSaved = { createOpen = false },
        )
    }
}

/**
 * Displays due and new Teilfragen separately with "Üben", optional "5 Teilfragen", and "Nicht gewusste üben (N)".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectWorkloadLine(
    workload: SubjectWorkload,
    onPractice: () -> Unit,
    onSmallRound: () -> Unit,
    onPractiseMissed: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            workload.totalCards == 0 -> Text(
                text = stringResource(R.string.learning_no_cards),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            workload.done -> {
                Text(
                    text = if (workload.waiting > 0) {
                        stringResource(R.string.learning_done_today_waiting, workload.waiting)
                    } else {
                        stringResource(R.string.learning_done_today)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (workload.missedOpenCount > 0) {
                    OutlinedButton(onClick = onPractiseMissed) {
                        Text(stringResource(R.string.learning_practise_missed, workload.missedOpenCount))
                    }
                }
            }
            else -> {
                val counts = buildList {
                    if (workload.dueCount > 0) add(stringResource(R.string.learning_due_count, workload.dueCount))
                    if (workload.newCount > 0) add(stringResource(R.string.learning_new_count, workload.newCount))
                    if (workload.waiting > 0) add(stringResource(R.string.learning_waiting, workload.waiting))
                }.joinToString(" · ")
                Text(
                    text = counts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(onClick = onPractice) {
                        Text(stringResource(R.string.learning_practise))
                    }
                    if (workload.remaining.size > SMALL_ROUND_SIZE) {
                        OutlinedButton(onClick = onSmallRound) {
                            Text(stringResource(R.string.learning_small_round))
                        }
                    }
                }
            }
        }
        if (workload.isRestDay && workload.totalCards > 0) {
            Text(
                text = stringResource(R.string.learning_rest_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Dialog for creating or renaming a **Fach**. */
@Composable
internal fun SubjectNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> SubjectSaveResult,
    onSaved: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.learning_subject_name)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { err -> { Text(stringResource(err)) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        when (onConfirm(name)) {
                            is SubjectSaveResult.Saved -> onSaved()
                            SubjectSaveResult.Blank -> error = R.string.learning_subject_blank
                            SubjectSaveResult.Duplicate -> error = R.string.learning_subject_duplicate
                            SubjectSaveResult.TooLong -> error = R.string.learning_subject_too_long
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )
}
