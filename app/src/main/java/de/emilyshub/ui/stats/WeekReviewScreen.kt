package de.emilyshub.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.ledger.Money
import de.emilyshub.stats.ComingWeek
import de.emilyshub.stats.Dated
import de.emilyshub.stats.DoneInWeek
import de.emilyshub.stats.ReviewWeek
import de.emilyshub.stats.WeekReview
import de.emilyshub.stats.WeekReviews
import de.emilyshub.ui.SectionTitle
import de.emilyshub.ui.languages.durationText
import de.emilyshub.ui.shortWeekdayDayAndMonth

/**
 * The Wochenrückblick of [week] (SPEC.md §1, §8; #170): "Diese Woche", what was done in it, and "Nächste Woche", what
 * comes; only numbers and titles, without marks, colours of warning or a comparison with weeks before, and what is empty
 * left out. The arrows go to the week before and after, up to the week it is now ([onWeekChange]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekReviewScreen(reviews: WeekReviews, week: ReviewWeek, onWeekChange: (ReviewWeek) -> Unit, onBack: () -> Unit) {
    var review by remember { mutableStateOf<WeekReview?>(null) }
    LaunchedEffect(week) { review = reviews.of(week) }
    // Anew with each week shown, so that one left open past Sunday goes on to the new week.
    val latest = remember(reviews, week) { reviews.thisWeek() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.week_review_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onWeekChange(week.previous) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.week_review_previous))
                }
                Text(
                    stringResource(R.string.week_review_span, week.monday.shortWeekdayDayAndMonth(), week.sunday.shortWeekdayDayAndMonth()),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onWeekChange(week.next) }, enabled = week.monday.isBefore(latest.monday)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.week_review_next))
                }
            }
            // The week shown only once read, so that the one before does not show under its dates.
            val shown = review?.takeIf { it.week == week } ?: return@Column
            if (shown.isEmpty) {
                Line(stringResource(R.string.week_review_empty))
                return@Column
            }
            if (!shown.done.isEmpty) {
                SectionTitle(stringResource(R.string.week_review_this_week))
                DoneLines(shown.done)
            }
            if (!shown.coming.isEmpty) {
                SectionTitle(stringResource(R.string.week_review_next_week))
                ComingLines(shown.coming)
            }
        }
    }
}

/** What was done in the week, each area only as far as there is something. */
@Composable
private fun DoneLines(done: DoneInWeek) {
    done.routines?.let { Line(stringResource(R.string.week_review_routines, it.done, it.of)) }
    done.longestStreak?.let { Line(pluralStringResource(R.plurals.week_review_streak, it.days, it.name, it.days)) }
    done.todos?.let { todos ->
        Line(pluralStringResource(R.plurals.week_review_todos_done, todos.count, todos.count))
        Titles(todos.titles)
    }
    done.energy?.let { Line(stringResource(R.string.week_review_energy, it)) }
    if (done.goals.isNotEmpty()) {
        Line(pluralStringResource(R.plurals.week_review_goals, done.goals.size, done.goals.size))
        Titles(done.goals)
    }
    done.languages?.let { languages ->
        val parts = listOfNotNull(
            languages.lessonMinutes.takeIf { it > 0 }?.let { stringResource(R.string.week_review_lessons, durationText(it)) },
            languages.daysPractised.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.week_review_practised, it, it) },
            languages.newlySure.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.week_review_sure, it, it) },
        )
        Line(stringResource(R.string.week_review_languages, parts.joinToString(" · ")))
    }
    done.learning?.let { learning ->
        val parts = listOfNotNull(
            learning.daysPractised.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.week_review_practised, it, it) },
            learning.newlySure.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.week_review_learning_sure, it, it) },
        )
        Line(stringResource(R.string.week_review_learning, parts.joinToString(" · ")))
    }
    done.expensesCents?.let { Line(stringResource(R.string.week_review_expenses, Money.format(it))) }
    done.restDays.takeIf { it > 0 }?.let { Line(pluralStringResource(R.plurals.week_review_rest_days, it, it)) }
}

/** What comes in the next week, each area only as far as there is something. */
@Composable
private fun ComingLines(coming: ComingWeek) {
    coming.todos?.let { todos ->
        Line(pluralStringResource(R.plurals.week_review_todos_due, todos.count, todos.count))
        Titles(todos.titles)
    }
    if (coming.subscriptions.isNotEmpty()) {
        Line(stringResource(R.string.week_review_subscriptions))
        Titles(coming.subscriptions.map { it.text() })
    }
    if (coming.exams.isNotEmpty()) {
        Line(stringResource(R.string.week_review_exams))
        Titles(coming.exams.map { it.text() })
    }
}

@Composable
private fun Dated.text(): String = stringResource(R.string.week_review_dated, name, date.shortWeekdayDayAndMonth())

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
}

/** Titles under a line, a little indented. */
@Composable
private fun Titles(titles: List<String>) {
    Column(Modifier.padding(start = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        titles.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
