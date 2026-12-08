package de.emilyshub.ui.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedAssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learningcore.SequenceEvaluation
import de.emilyshub.learningcore.SequenceItem

/**
 * One-handed tap-to-order and reorder board shared between **Lernen** (`KIND_SEQUENCE`) and **Sprachen**
 * (sentence-order `CardPrompt.ORDER`) (#204).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SequenceOrderBoard(
    shuffledItems: List<SequenceItem>,
    selectedIds: List<Int>,
    evaluation: SequenceEvaluation?,
    expectedSteps: List<String>,
    onTapAvailable: (SequenceItem) -> Unit,
    onTapSelected: (Int) -> Unit,
    onMoveSelected: (fromIndex: Int, toIndex: Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    compactChips: Boolean = false,
) {
    val byId = shuffledItems.associateBy { it.id }
    val selectedItems = selectedIds.mapNotNull { byId[it] }
    val selectedSet = selectedIds.toSet()
    val availableItems = shuffledItems.filter { it.id !in selectedSet }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedItems.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selectedItems.forEachIndexed { index, item ->
                    val positionCorrect = evaluation?.correctPositions?.getOrNull(index)
                    val containerColor = when (positionCorrect) {
                        true -> MaterialTheme.colorScheme.primaryContainer
                        false -> MaterialTheme.colorScheme.errorContainer
                        null -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val contentColor = when (positionCorrect) {
                        true -> MaterialTheme.colorScheme.onPrimaryContainer
                        false -> MaterialTheme.colorScheme.onErrorContainer
                        null -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    OutlinedCard(
                        onClick = { if (evaluation == null) onTapSelected(item.id) },
                        enabled = evaluation == null,
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = containerColor,
                            contentColor = contentColor,
                            disabledContainerColor = containerColor,
                            disabledContentColor = contentColor,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "${index + 1}.",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (evaluation == null) {
                                IconButton(
                                    onClick = { onMoveSelected(index, index - 1) },
                                    enabled = index > 0,
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.learning_sequence_move_up),
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveSelected(index, index + 1) },
                                    enabled = index < selectedItems.lastIndex,
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.learning_sequence_move_down),
                                    )
                                }
                            }
                        }
                    }
                }
                if (evaluation == null) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.sequence_reset))
                    }
                }
            }
        }

        if (evaluation == null && availableItems.isNotEmpty()) {
            if (compactChips) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    availableItems.forEach { item ->
                        ElevatedAssistChip(
                            onClick = { onTapAvailable(item) },
                            label = { Text(item.text) },
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableItems.forEach { item ->
                        OutlinedCard(
                            onClick = { onTapAvailable(item) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        if (evaluation != null) {
            val verdictRes = when {
                evaluation.isAllCorrect -> R.string.sequence_verdict_all_right
                evaluation.isSingleSwap -> R.string.sequence_verdict_single_swap
                else -> R.string.sequence_verdict_more_errors
            }
            val verdictColor = when {
                evaluation.isAllCorrect -> MaterialTheme.colorScheme.primary
                evaluation.isSingleSwap -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.error
            }
            Text(
                text = stringResource(verdictRes),
                style = MaterialTheme.typography.labelLarge,
                color = verdictColor,
                fontWeight = FontWeight.SemiBold,
            )
            if (!evaluation.isAllCorrect) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.sequence_correct_order_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    expectedSteps.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}
