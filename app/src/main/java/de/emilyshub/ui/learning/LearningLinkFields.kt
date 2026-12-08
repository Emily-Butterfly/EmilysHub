package de.emilyshub.ui.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningDailyLimits
import de.emilyshub.learning.LearningExamChoice
import de.emilyshub.learning.Subject
import de.emilyshub.ui.ChoiceChip
import kotlin.math.roundToInt

/** Active Lernen subjects, ordered by name. */
@Composable
fun rememberOfferedSubjects(learning: Learning): List<Subject> {
    val all by remember(learning) { learning.observeActiveSubjects() }.collectAsState(initial = emptyList())
    return all
}

/** Active Lernen exam choices for Wish editor. */
@Composable
fun rememberOfferedLearningExams(learning: Learning): List<LearningExamChoice> {
    val all by remember(learning) { learning.observeAllExamChoices() }.collectAsState(initial = emptyList())
    return all
}

/**
 * "Erledigt durch Lernen" of a routine (#199): one of the active subjects of [offered], or "Nein" ([selected] null).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningSubjectField(offered: List<Subject>, selected: Long?, onChange: (Long?) -> Unit) {
    if (offered.isEmpty() && selected == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.routine_learning), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(stringResource(R.string.routine_vocabulary_none), chosen = selected == null) { onChange(null) }
            offered.forEach { subject -> ChoiceChip(subject.name, chosen = selected == subject.id) { onChange(subject.id) } }
        }
        Text(
            stringResource(R.string.routine_learning_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Optional Lernen exam part of a goal (#199): choose one of [offered] exams or "Keine".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningExamGoalField(
    offered: List<LearningExamChoice>,
    selectedExamId: Long?,
    onChange: (Long?) -> Unit,
) {
    if (offered.isEmpty() && selectedExamId == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.wish_learning_exam), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(stringResource(R.string.wish_learning_exam_none), chosen = selectedExamId == null) { onChange(null) }
            offered.forEach { exam ->
                ChoiceChip(exam.label, chosen = selectedExamId == exam.examId) { onChange(exam.examId) }
            }
        }
    }
}

/**
 * Optional Lernen "N sichere Teilfragen" target of a goal (#199): choose a subject and target count.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningCardsGoalField(
    offered: List<Subject>,
    subjectId: Long?,
    count: String,
    invalid: Boolean,
    onSubjectChange: (Long?) -> Unit,
    onCountChange: (String) -> Unit,
) {
    if (offered.isEmpty() && subjectId == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.wish_learning_cards), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(stringResource(R.string.wish_card_goal_none), chosen = subjectId == null) { onSubjectChange(null) }
            offered.forEach { subject -> ChoiceChip(subject.name, chosen = subjectId == subject.id) { onSubjectChange(subject.id) } }
        }
        if (subjectId != null) {
            OutlinedTextField(
                value = count,
                onValueChange = onCountChange,
                label = { Text(stringResource(R.string.wish_learning_cards_count)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = invalid,
                supportingText = if (invalid) ({ Text(stringResource(R.string.wish_card_goal_count_invalid)) }) else null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Dialog for configuring a Lernen daily backlog limit (per subject 20–500 or overall 20–1000, step 10, or no limit; #199).
 */
@Composable
internal fun LearningLimitDialog(
    title: Int,
    text: Int,
    current: Int?,
    range: IntRange,
    onConfirm: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var limited by rememberSaveable { mutableStateOf(current != null) }
    var value by rememberSaveable { mutableFloatStateOf((current ?: range.first).toFloat()) }
    val step = LearningDailyLimits.STEP
    val chosen = (value.roundToInt() / step * step).coerceIn(range)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(text))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = !limited, role = Role.Checkbox) { limited = !it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = !limited, onCheckedChange = null)
                    Text(stringResource(R.string.cards_limit_none), modifier = Modifier.padding(start = 12.dp))
                }
                if (limited) {
                    Text(chosen.toString(), style = MaterialTheme.typography.titleMedium)
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = range.first.toFloat()..range.last.toFloat(),
                        steps = (range.last - range.first) / step - 1,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen.takeIf { limited }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
