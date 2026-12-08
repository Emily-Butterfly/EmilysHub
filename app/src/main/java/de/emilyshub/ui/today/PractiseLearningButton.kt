package de.emilyshub.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.learning.Learning
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Compact "Lernen üben" button atop Heute (#199), left of the Sprachen vocabulary icon and hidden on "Gestern":
 * visible only while at least one active Lernen subject has open Teilfragen today.
 * Single subject: starts its round directly; multiple subjects: opens a small menu sorted by most open first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun PractiseLearningButton(learning: Learning, day: Day, onPractise: (subjectId: Long) -> Unit) {
    val subjects by remember(learning, day) { day.dates().flatMapLatest { learning.observeOpenSubjects(it) } }
        .collectAsState(initial = emptyList())
    if (subjects.isEmpty()) return
    var choosing by rememberSaveable { mutableStateOf(false) }
    val single = subjects.singleOrNull()
    if (single != null && choosing) SideEffect { choosing = false }
    Box {
        IconButton(onClick = { if (single != null) onPractise(single.id) else choosing = true }) {
            Icon(painterResource(R.drawable.ic_school), contentDescription = stringResource(R.string.today_practise_learning))
        }
        DropdownMenu(expanded = choosing && single == null, onDismissRequest = { choosing = false }) {
            subjects.forEach { subject ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.today_practise_language, subject.name, subject.open)) },
                    onClick = {
                        choosing = false
                        onPractise(subject.id)
                    },
                )
            }
        }
    }
}

/**
 * Watches Lernen workloads while the app is shown so that any subject reaching its daily limit with more waiting
 * completes its linked routines even without a new answer (#199).
 */
@Composable
fun LearningWorkloadsDoneWhileShown(learning: Learning, day: Day) {
    LaunchedEffect(learning, day) { learning.tellDoneAtLimit(day.dates()) }
}
