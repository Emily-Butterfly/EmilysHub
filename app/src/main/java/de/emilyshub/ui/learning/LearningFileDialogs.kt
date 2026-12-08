package de.emilyshub.ui.learning

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.ClozeText
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningField
import de.emilyshub.learning.LearningFile
import de.emilyshub.learning.LearningSyncPlan
import de.emilyshub.learning.MissingCardAction
import de.emilyshub.ui.launchNow

/**
 * Preview and apply dialog for reconciling a JSON **Lerndatei** against a **Fach** (#200):
 * shows „X neu · Y geändert · Z unverändert“, unreadable/duplicate hints, new topics/Schlagwörter,
 * field-level `alt → neu` diffs with per-card „Neu einplanen“ toggle (pre-selected from the file when set),
 * dropped Teilfragen warnings, and optional „Nicht mehr in Datei: N“ cards with explicit Behalten/Archivieren/Löschen
 * choices (never silently deleted).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningFilePreviewDialog(
    learning: Learning,
    subjectId: Long,
    read: LearningFile.Read,
    onDismiss: () -> Unit,
) {
    val plan by produceState<LearningSyncPlan?>(null, learning, subjectId, read) {
        value = learning.evaluateSync(subjectId, read)
    }
    var rescheduleIds by remember { mutableStateOf(emptySet<Long>()) }
    var rescheduleInitialized by remember { mutableStateOf(false) }
    var importAddedInactive by rememberSaveable { mutableStateOf(false) }
    var missingActions by remember { mutableStateOf(emptyMap<Long, MissingCardAction>()) }
    var showAdded by rememberSaveable { mutableStateOf(false) }
    var showChanged by rememberSaveable { mutableStateOf(true) }
    var showMissing by rememberSaveable { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val shown = plan

    LaunchedEffect(shown) {
        if (shown != null && !rescheduleInitialized) {
            rescheduleIds = shown.changed
                .filter { it.defaultReschedule }
                .mapTo(mutableSetOf()) { it.card.id }
            importAddedInactive = shown.added.size >= 50
            rescheduleInitialized = true
        }
    }

    val hasActionableWork = shown != null && (
        shown.added.isNotEmpty() ||
            shown.changed.isNotEmpty() ||
            missingActions.values.any { it != MissingCardAction.Keep }
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_file_sync)) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (shown == null) return@Column

                if (shown.upToDate && read.unreadable.isEmpty() && read.duplicate.isEmpty()) {
                    Text(
                        stringResource(R.string.learning_file_up_to_date),
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Text(
                        stringResource(
                            R.string.learning_file_summary,
                            shown.added.size,
                            shown.changed.size,
                            shown.unchanged,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                LearningFileHints(read, shown)

                if (shown.added.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { importAddedInactive = !importAddedInactive },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = importAddedInactive,
                            onCheckedChange = { importAddedInactive = it },
                        )
                        Text(
                            stringResource(R.string.learning_file_import_inactive),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    FoldSection(
                        title = pluralStringResource(R.plurals.learning_file_added, shown.added.size, shown.added.size),
                        open = showAdded,
                        onToggle = { showAdded = !showAdded },
                    )
                    if (showAdded) {
                        shown.added.forEach { card ->
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    ClozeText.parse(card.text).plainText,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                val meta = listOfNotNull(
                                    card.topic,
                                    card.source.ifEmpty { null },
                                    card.edition.ifEmpty { null },
                                ).joinToString(" · ")
                                if (meta.isNotEmpty()) MutedHint(meta)
                            }
                        }
                    }
                }

                if (shown.changed.isNotEmpty()) {
                    FoldSection(
                        title = pluralStringResource(R.plurals.learning_file_changed, shown.changed.size, shown.changed.size),
                        open = showChanged,
                        onToggle = { showChanged = !showChanged },
                    )
                    if (showChanged) {
                        shown.changed.forEach { change ->
                            val isRescheduled = change.card.id in rescheduleIds
                            val toggleReschedule = {
                                rescheduleIds = if (isRescheduled) {
                                    rescheduleIds - change.card.id
                                } else {
                                    rescheduleIds + change.card.id
                                }
                            }
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    change.incoming.id,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                change.fields.forEach { field ->
                                    MutedHint(stringResource(labelOf(field.field)))
                                    Text(
                                        "${field.old.ifEmpty { "–" }} → ${field.new.ifEmpty { "–" }}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (change.droppedSubquestions.isNotEmpty()) {
                                    MutedHint(
                                        stringResource(
                                            R.string.learning_file_dropped_subquestions,
                                            change.droppedSubquestions.joinToString(", "),
                                        ),
                                    )
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = toggleReschedule),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = isRescheduled, onCheckedChange = { toggleReschedule() })
                                    Text(
                                        stringResource(R.string.learning_file_reschedule),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                if (shown.missingInFile.isNotEmpty()) {
                    FoldSection(
                        title = pluralStringResource(
                            R.plurals.learning_file_missing,
                            shown.missingInFile.size,
                            shown.missingInFile.size,
                        ),
                        open = showMissing,
                        onToggle = { showMissing = !showMissing },
                    )
                    if (showMissing) {
                        shown.missingInFile.forEach { missing ->
                            val selectedAction = missingActions[missing.id] ?: MissingCardAction.Keep
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    missing.searchText.ifBlank { ClozeText.parse(missing.text).plainText },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MissingCardAction.entries.forEach { action ->
                                        val label = when (action) {
                                            MissingCardAction.Keep -> R.string.learning_file_missing_keep
                                            MissingCardAction.Archive -> R.string.learning_file_missing_archive
                                            MissingCardAction.Delete -> R.string.learning_file_missing_delete
                                        }
                                        FilterChip(
                                            selected = selectedAction == action,
                                            onClick = { missingActions = missingActions + (missing.id to action) },
                                            label = { Text(stringResource(label)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (shown != null && !shown.upToDate) {
                TextButton(
                    enabled = !taking && hasActionableWork,
                    onClick = {
                        taking = true
                        scope.launchNow {
                            val applied = learning.applySync(
                                subjectId = subjectId,
                                read = read,
                                rescheduleCardIds = rescheduleIds,
                                missingCardActions = missingActions,
                                importAddedInactive = importAddedInactive,
                            )
                            Toast.makeText(
                                context,
                                resources.getString(R.string.learning_file_taken, applied.created, applied.changed),
                                Toast.LENGTH_LONG,
                            ).show()
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.learning_file_take_over)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
            }
        },
        dismissButton = {
            if (shown != null && !shown.upToDate) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Shown when a picked **Lerndatei** is refused or contains no valid cards. */
@Composable
fun LearningFileRefusedDialog(file: LearningFile, onDismiss: () -> Unit) {
    val text = when (file) {
        LearningFile.TooLarge -> stringResource(R.string.learning_file_too_large)
        LearningFile.TooMany -> stringResource(R.string.learning_file_too_many)
        LearningFile.NotLearningFile -> stringResource(R.string.learning_file_not_learning_file)
        is LearningFile.Read -> stringResource(R.string.learning_file_none)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_file_sync)) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
private fun LearningFileHints(read: LearningFile.Read, plan: LearningSyncPlan) {
    if (read.unreadable.isNotEmpty()) {
        MutedHint(
            pluralStringResource(
                R.plurals.learning_file_unreadable,
                read.unreadable.size,
                read.unreadable.size,
                read.unreadable.joinToString(", "),
            ),
        )
    }
    if (read.duplicate.isNotEmpty()) {
        val dupIds = read.duplicate.map { it.id }.distinct().joinToString(", ")
        MutedHint(
            pluralStringResource(
                R.plurals.learning_file_duplicate,
                read.duplicate.size,
                read.duplicate.size,
                dupIds,
            ),
        )
    }
    if (plan.newTopics.isNotEmpty()) {
        MutedHint(
            pluralStringResource(
                R.plurals.learning_file_new_topics,
                plan.newTopics.size,
                plan.newTopics.size,
                plan.newTopics.joinToString(", "),
            ),
        )
    }
    if (plan.newKeywords.isNotEmpty()) {
        MutedHint(
            pluralStringResource(
                R.plurals.learning_file_new_keywords,
                plan.newKeywords.size,
                plan.newKeywords.size,
                plan.newKeywords.joinToString(", "),
            ),
        )
    }
}

@Composable
private fun FoldSection(title: String, open: Boolean, onToggle: () -> Unit) {
    Text(
        (if (open) "▾ " else "▸ ") + title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
    )
}

@Composable
private fun MutedHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun labelOf(field: LearningField): Int = when (field) {
    LearningField.Text -> R.string.learning_file_field_text
    LearningField.Note -> R.string.learning_file_field_note
    LearningField.Source -> R.string.learning_file_field_source
    LearningField.Edition -> R.string.learning_file_field_edition
    LearningField.Topic -> R.string.learning_file_field_topic
    LearningField.Keywords -> R.string.learning_file_field_keywords
}
