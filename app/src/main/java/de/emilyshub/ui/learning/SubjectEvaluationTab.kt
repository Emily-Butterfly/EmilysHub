package de.emilyshub.ui.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.LearningEvaluation
import de.emilyshub.learning.LearningPractised
import de.emilyshub.ui.PlaceholderScreen

/**
 * Quiet **Auswertung** tab for a single **Fach** in **Lernen** (#198):
 * shows total, sure, due today, and stuck Teilfragen, practised days and known percentage
 * (excluding each Teilfrage's very first answer), and the 7-day forecast — deliberately without
 * teachers, lesson hours, prices, or charts (CONTEXT.md).
 */
@Composable
internal fun SubjectEvaluationTab(evaluation: LearningEvaluation?) {
    if (evaluation == null) return
    if (evaluation.totalSubquestions == 0 && evaluation.practised.total.answers == 0) {
        PlaceholderScreen(stringResource(R.string.learning_evaluation_empty), PaddingValues())
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (evaluation.stuckSubquestions > 0) {
                            stringResource(
                                R.string.learning_evaluation_subquestions_stuck,
                                evaluation.totalSubquestions,
                                evaluation.sureSubquestions,
                                evaluation.dueTodaySubquestions,
                                evaluation.stuckSubquestions,
                            )
                        } else {
                            stringResource(
                                R.string.learning_evaluation_subquestions,
                                evaluation.totalSubquestions,
                                evaluation.sureSubquestions,
                                evaluation.dueTodaySubquestions,
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    LearningPractisedLines(evaluation.practised)
                    evaluation.preview?.let { preview ->
                        Text(
                            text = stringResource(R.string.evaluation_preview, preview.tomorrow, preview.nextWeek),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LearningPractisedLines(practised: LearningPractised) {
    with(practised) {
        LearningPractisedLine(
            days = pluralStringResource(R.plurals.evaluation_practised_month, daysOfMonth, month.days, daysOfMonth),
            tally = month,
        )
        LearningPractisedLine(
            days = pluralStringResource(R.plurals.evaluation_practised_year, year.days, year.days),
            tally = year,
        )
        LearningPractisedLine(
            days = pluralStringResource(R.plurals.evaluation_practised_total, total.days, total.days),
            tally = total,
        )
    }
}

@Composable
private fun LearningPractisedLine(days: String, tally: LearningPractised.Tally) {
    val parts = listOfNotNull(
        days,
        pluralStringResource(R.plurals.evaluation_practised_answers, tally.answers, tally.answers),
        tally.knownPercent?.let { stringResource(R.string.evaluation_practised_known, it) },
    )
    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
}
