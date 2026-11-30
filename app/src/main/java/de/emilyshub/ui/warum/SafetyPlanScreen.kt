package de.emilyshub.ui.warum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.ui.MoreMenu
import de.emilyshub.ui.MoreMenuItem
import de.emilyshub.ui.fields.LengthHint
import de.emilyshub.ui.launchNow
import de.emilyshub.warum.PlanEntry
import de.emilyshub.warum.PlanPart
import de.emilyshub.warum.PlanProblem
import de.emilyshub.warum.PlanSection
import de.emilyshub.warum.SafetyPlan
import java.io.Serializable

/**
 * Mein Plan, the plan for hard moments of Mein Warum (SPEC.md §18; #177). Looked at, it is calm and large: one section
 * under the other, without those empty or hidden, and no buttons but the pen. Edited, all six sections show, each with
 * "+" for a new entry and a menu to rename or hide it, and its entries to change, move and delete as the Gründe are; an
 * entry or a heading is written on a page of its own. Empty, it says what it is for. Back from editing leads to it looked at.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyPlanScreen(plan: SafetyPlan, onBack: () -> Unit) {
    val parts by remember(plan) { plan.parts() }.collectAsState(initial = null)
    var editing by rememberSaveable { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf<Writing?>(null) }
    // Where the sections edited were scrolled to, still there once an entry is written.
    val list = rememberLazyListState()
    val shownParts = parts
    writing?.let { now ->
        if (shownParts != null) WritingPage(plan, now, shownParts, onClose = { writing = null })
        return
    }
    BackHandler(enabled = editing) { editing = false }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.warum_plan), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    IconButton(onClick = { editing = !editing }) {
                        Icon(
                            if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                            contentDescription = stringResource(if (editing) R.string.warum_edit_done else R.string.warum_edit),
                        )
                    }
                },
            )
        },
    ) { contentPadding ->
        val shown = parts ?: return@Scaffold
        when {
            editing -> Editing(plan, shown, list, contentPadding, onWrite = { writing = it })
            shown.all { it.entries.isEmpty() } -> Empty(contentPadding, onStart = { editing = true })
            else -> LookedAt(shown.filter { it.shown }, contentPadding)
        }
    }
}

/** The heading the app gives [section]. */
@Composable
private fun headingOf(section: PlanSection): String = stringResource(
    when (section) {
        PlanSection.WarningSigns -> R.string.plan_section_warning_signs
        PlanSection.Coping -> R.string.plan_section_coping
        PlanSection.Distraction -> R.string.plan_section_distraction
        PlanSection.Helpers -> R.string.plan_section_helpers
        PlanSection.Professionals -> R.string.plan_section_professionals
        PlanSection.Safety -> R.string.plan_section_safety
    },
)

/** The heading [part] stands under: her own, or the app's. */
@Composable
private fun headingOf(part: PlanPart): String = part.title ?: headingOf(part.section)

/** A plan with nothing to show: what it is for, and the way to writing it. */
@Composable
private fun Empty(contentPadding: PaddingValues, onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Text(
            stringResource(R.string.plan_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onStart) { Text(stringResource(R.string.plan_start)) }
    }
}

/** The [parts] to show, calm and large, one under the other. */
@Composable
private fun LookedAt(parts: List<PlanPart>, contentPadding: PaddingValues) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(parts, key = { it.section.stored }) { part ->
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    headingOf(part),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                part.entries.forEach { entry ->
                    Text(entry.text, style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
    }
}

/** What is being written on its own page: an entry or a section's heading. Serializable, to outlive rotation. */
private sealed interface Writing : Serializable {
    /** An entry of [section], [id] none for a new one, starting out as [text]. */
    data class Entry(val section: PlanSection, val id: Long?, val text: String) : Writing

    /** The heading of [section]. */
    data class Heading(val section: PlanSection) : Writing
}

/** All six sections, to rename, hide and fill; an entry or a heading is written on its own page ([onWrite]). */
@Composable
private fun Editing(plan: SafetyPlan, parts: List<PlanPart>, list: LazyListState, contentPadding: PaddingValues, onWrite: (Writing) -> Unit) {
    val scope = rememberCoroutineScope()
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize(), state = list, contentPadding = contentPadding) {
        parts.forEach { part ->
            item(key = part.section.stored) {
                val heading = headingOf(part)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 4.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            heading,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (part.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (part.hidden) {
                            Text(
                                stringResource(R.string.plan_section_hidden),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { onWrite(Writing.Entry(part.section, null, "")) }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.plan_add_to, heading))
                    }
                    var open by remember { mutableStateOf(false) }
                    MoreMenu(heading, expanded = open, onExpandedChange = { open = it }) { close ->
                        MoreMenuItem(stringResource(R.string.plan_rename), close) { onWrite(Writing.Heading(part.section)) }
                        MoreMenuItem(stringResource(if (part.hidden) R.string.plan_show else R.string.plan_hide), close) {
                            scope.launchNow { plan.hide(part.section, hidden = !part.hidden) }
                        }
                    }
                }
            }
            items(part.entries, key = { it.id }) { entry ->
                EditedEntry(
                    entry,
                    onChange = { onWrite(Writing.Entry(part.section, entry.id, entry.text)) },
                    onForward = { scope.launchNow { plan.forward(entry.id) } },
                    onBack = { scope.launchNow { plan.back(entry.id) } },
                    onDelete = { deleting = entry.id },
                )
            }
            item(key = "end-${part.section.stored}") { HorizontalDivider(Modifier.padding(top = 8.dp)) }
        }
    }

    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.plan_delete_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        scope.launchNow { plan.delete(id) }
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** An entry being edited: tapped, it is changed; its menu changes, moves or deletes it. */
@Composable
private fun EditedEntry(entry: PlanEntry, onChange: () -> Unit, onForward: () -> Unit, onBack: () -> Unit, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            entry.text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onChange)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        var open by remember { mutableStateOf(false) }
        MoreMenu(entry.text, expanded = open, onExpandedChange = { open = it }) { close ->
            MoreMenuItem(stringResource(R.string.warum_change), close, onChange)
            MoreMenuItem(stringResource(R.string.warum_forward), close, onForward)
            MoreMenuItem(stringResource(R.string.warum_back), close, onBack)
            MoreMenuItem(stringResource(R.string.delete), close, onDelete)
        }
    }
}

/**
 * The page [writing] is written on: an entry, new or changed, or a section's heading, starting from the one it has;
 * saved, it closes, else it says why not. Back leaves it unsaved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WritingPage(plan: SafetyPlan, writing: Writing, parts: List<PlanPart>, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val renamed = (writing as? Writing.Heading)?.let { now -> parts.first { it.section == now.section } }
    val default = renamed?.let { headingOf(it.section) }
    var text by rememberSaveable(writing) {
        mutableStateOf(
            when (writing) {
                is Writing.Entry -> writing.text
                is Writing.Heading -> renamed?.title ?: default.orEmpty()
            },
        )
    }
    var problem by remember(writing) { mutableStateOf<Int?>(null) }
    BackHandler(onBack = onClose)

    fun save() = scope.launchNow {
        when (writing) {
            is Writing.Entry -> {
                val saving = if (writing.id == null) plan.add(writing.section, text) else plan.change(writing.id, text)
                when (saving) {
                    is Saving.Saved -> onClose()
                    is Saving.Refused -> problem = messageOf(saving.problems.first())
                }
            }
            is Writing.Heading ->
                // Her heading as the app's: the app's, also once its wording changes.
                if (plan.rename(writing.section, text.takeIf { InputText.singleLine(it) != default }.orEmpty())) onClose() else problem = R.string.text_too_long
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when (writing) {
                                is Writing.Entry -> if (writing.id == null) R.string.plan_entry_new else R.string.plan_entry_edit
                                is Writing.Heading -> R.string.plan_rename
                            },
                        ),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = { TextButton(onClick = { save() }) { Text(stringResource(R.string.save)) } },
            )
        },
    ) { contentPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(16.dp),
        ) {
            val max = if (writing is Writing.Entry) SafetyPlan.ENTRY_MAX else SafetyPlan.TITLE_MAX
            OutlinedTextField(
                value = text,
                onValueChange = {
                    problem = null
                    // An entry is on one line: a line break typed is a space, as it is saved.
                    text = if (writing is Writing.Entry) it.replace('\n', ' ') else it
                },
                label = { Text(stringResource(if (writing is Writing.Entry) R.string.plan_entry else R.string.plan_heading)) },
                minLines = if (writing is Writing.Entry) 2 else 1,
                singleLine = writing is Writing.Heading,
                isError = problem != null,
                supportingText = {
                    when {
                        problem != null -> Text(stringResource(checkNotNull(problem), max))
                        default != null -> Text(stringResource(R.string.plan_rename_hint, default))
                        else -> LengthHint(InputText.lengthOf(text), max)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun messageOf(problem: PlanProblem) = when (problem) {
    PlanProblem.Empty -> R.string.plan_entry_empty
    PlanProblem.TooLong -> R.string.text_too_long
    PlanProblem.Gone -> R.string.plan_entry_gone
}
