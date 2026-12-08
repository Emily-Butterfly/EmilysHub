package de.emilyshub.ui.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.Learning
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.generator.GeneratorCategory
import de.emilyshub.learningcore.generator.GeneratorInput
import de.emilyshub.learningcore.generator.GeneratorInputSpec
import de.emilyshub.learningcore.generator.GeneratorRegistry
import de.emilyshub.learningcore.generator.GeneratorRule
import de.emilyshub.learningcore.generator.MiniSeriesPhase
import de.emilyshub.learningcore.generator.MiniSeriesSession
import de.emilyshub.ui.launchNow

/**
 * Catalog of rule-based exercise generators for a **Fach** in **Lernen** (#208):
 * lets the user inspect primary-source metadata (`quelle`/`stand`), schedule individual rule levels
 * as FSRS **Teilfragen** (0 bytes of stored tasks), or jump directly into a mini-series.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LearningGeneratorsScreen(
    learning: Learning,
    subjectId: Long,
    onPractiseGenerator: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val activeByRuleId by remember(learning, subjectId) {
        learning.observeGeneratorStatus(subjectId)
    }.collectAsState(initial = emptyMap())
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learning_generators_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GeneratorCategory.entries.forEach { category ->
                val rules = GeneratorRegistry.byCategory(category)
                if (rules.isNotEmpty()) {
                    item(key = "cat_${category.id}") {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .semantics { heading() },
                        )
                    }
                    items(rules, key = { it.id }) { rule ->
                        val activeSub = activeByRuleId[rule.id]
                        GeneratorCatalogCard(
                            rule = rule,
                            active = activeSub != null,
                            onToggleActive = {
                                scope.launchNow {
                                    if (activeSub == null) {
                                        learning.activateGenerator(subjectId, rule.id)
                                    } else {
                                        learning.deactivateGenerator(subjectId, rule.id)
                                    }
                                }
                            },
                            onPractise = {
                                scope.launchNow {
                                    val subId = activeSub?.id ?: learning.activateGenerator(subjectId, rule.id)
                                    if (subId != null) onPractiseGenerator(subId)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneratorCatalogCard(
    rule: GeneratorRule,
    active: Boolean,
    onToggleActive: () -> Unit,
    onPractise: () -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = rule.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = rule.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.learning_generator_source_edition, rule.source, rule.edition),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(onClick = onPractise) {
                    Text(stringResource(R.string.learning_practise))
                }
                OutlinedButton(onClick = onToggleActive) {
                    Text(
                        stringResource(
                            if (active) R.string.learning_generator_active else R.string.learning_generator_activate,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Interactive content for one due occurrence of a [GeneratorRule] inside [LearningPracticeScreen]:
 * - Worked Examples phase on very first start
 * - 3–5 random task mini-series with instant feedback, solution steps, and clinical caveats
 * - Summary with suggested FSRS rating and manual 4-button rating bar
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GeneratorMiniSeriesContent(
    session: MiniSeriesSession,
    intervals: Map<Rating, Int>,
    ratingEnabled: Boolean,
    onSessionChange: (MiniSeriesSession) -> Unit,
    onRate: (Rating) -> Unit,
) {
    val rule = session.rule
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.learning_generator_source_edition, rule.source, rule.edition),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when (val phase = session.phase) {
            MiniSeriesPhase.WorkedExamples -> {
                Text(
                    text = stringResource(R.string.learning_generator_examples_heading),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                rule.workedExamples.forEach { example ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = example.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(text = example.prompt, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = example.solutionSteps,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = example.finalAnswer,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Button(
                    onClick = { onSessionChange(session.acknowledgeExamples()) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.learning_generator_examples_start))
                }
            }

            is MiniSeriesPhase.Task -> {
                val task = session.currentTask ?: return@Column
                val result = session.currentResult
                var numberText by remember(phase.index) { mutableStateOf("") }
                var selectedChoice by remember(phase.index) { mutableStateOf<String?>(null) }
                var textValue by remember(phase.index) { mutableStateOf("") }

                Text(
                    text = stringResource(
                        R.string.learning_generator_task_progress,
                        phase.index + 1,
                        session.tasks.size,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(text = task.prompt, style = MaterialTheme.typography.bodyLarge)

                        if (result == null) {
                            when (val spec = task.inputSpec) {
                                is GeneratorInputSpec.Number -> {
                                    val label = if (spec.unit.isNotEmpty()) "${spec.label} (${spec.unit})" else spec.label
                                    OutlinedTextField(
                                        value = numberText,
                                        onValueChange = { numberText = it },
                                        label = { Text(label) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                is GeneratorInputSpec.NumberAndChoice -> {
                                    val label = if (spec.unit.isNotEmpty()) "${spec.numberLabel} (${spec.unit})" else spec.numberLabel
                                    OutlinedTextField(
                                        value = numberText,
                                        onValueChange = { numberText = it },
                                        label = { Text(label) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(text = spec.choiceLabel, style = MaterialTheme.typography.labelMedium)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        spec.choices.forEach { option ->
                                            FilterChip(
                                                selected = selectedChoice == option,
                                                onClick = { selectedChoice = option },
                                                label = { Text(option) },
                                            )
                                        }
                                    }
                                }
                                is GeneratorInputSpec.Choice -> {
                                    Text(text = spec.label, style = MaterialTheme.typography.labelMedium)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        spec.choices.forEach { option ->
                                            FilterChip(
                                                selected = selectedChoice == option,
                                                onClick = { selectedChoice = option },
                                                label = { Text(option) },
                                            )
                                        }
                                    }
                                }
                                is GeneratorInputSpec.Text -> {
                                    OutlinedTextField(
                                        value = textValue,
                                        onValueChange = { textValue = it },
                                        label = { Text(spec.label) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (result.correct) {
                                    stringResource(R.string.learning_generator_result_correct)
                                } else {
                                    stringResource(R.string.learning_generator_result_wrong, result.expectedDisplay)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (result.correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = result.solutionSteps,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            result.caveat?.let { caveat ->
                                Text(
                                    text = caveat,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (result == null) {
                    Button(
                        onClick = {
                            onSessionChange(
                                session.submitAnswer(
                                    GeneratorInput(
                                        numberText = numberText,
                                        selectedChoice = selectedChoice,
                                        text = textValue,
                                    ),
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.learning_practice_check))
                    }
                    TextButton(
                        onClick = { onSessionChange(session.revealCurrent()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.learning_generator_reveal_solution))
                    }
                } else {
                    val isLast = phase.index == session.tasks.lastIndex
                    Button(
                        onClick = { onSessionChange(session.nextTask()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                if (isLast) R.string.learning_generator_to_summary else R.string.learning_generator_next,
                            ),
                        )
                    }
                }
            }

            is MiniSeriesPhase.Summary -> {
                val suggestedLabel = when (phase.suggestedRating) {
                    Rating.Again -> stringResource(R.string.learning_rating_again)
                    Rating.Hard -> stringResource(R.string.learning_rating_hard)
                    Rating.Good -> stringResource(R.string.learning_rating_good)
                    Rating.Easy -> stringResource(R.string.learning_rating_easy)
                }
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.learning_generator_summary_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(
                                R.string.learning_generator_summary_score,
                                phase.correctCount,
                                phase.totalCount,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.learning_generator_summary_suggestion, suggestedLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.weight(1f, fill = false))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GeneratorRatingButton(
                        label = stringResource(R.string.learning_rating_again),
                        days = intervals[Rating.Again] ?: 1,
                        enabled = ratingEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onRate(Rating.Again) },
                    )
                    GeneratorRatingButton(
                        label = stringResource(R.string.learning_rating_hard),
                        days = intervals[Rating.Hard] ?: 1,
                        enabled = ratingEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onRate(Rating.Hard) },
                    )
                    GeneratorRatingButton(
                        label = stringResource(R.string.learning_rating_good),
                        days = intervals[Rating.Good] ?: 1,
                        enabled = ratingEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onRate(Rating.Good) },
                    )
                    GeneratorRatingButton(
                        label = stringResource(R.string.learning_rating_easy),
                        days = intervals[Rating.Easy] ?: 1,
                        enabled = ratingEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onRate(Rating.Easy) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GeneratorRatingButton(
    label: String,
    days: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, maxLines = 1)
            Text(
                text = stringResource(R.string.learning_interval_days, days),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
