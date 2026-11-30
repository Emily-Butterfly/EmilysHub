package de.emilyshub.ui.tracking

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.emilyshub.Hub
import de.emilyshub.R
import de.emilyshub.tracking.HistoryRange
import de.emilyshub.tracking.Tracking
import de.emilyshub.tracking.TrackingModules
import de.emilyshub.tracking.Week
import de.emilyshub.ui.fields.DateDialog
import de.emilyshub.ui.island.IslandGate
import de.emilyshub.ui.island.IslandTexts
import de.emilyshub.ui.island.rememberIslandLoad
import de.emilyshub.ui.island.touchesIsland
import de.emilyshub.ui.numericDate
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Tracking in the tab of Sonstiges (SPEC.md §17): behind its [IslandGate], as the Doku is, and only once unlocked its
 * [pages] ([onPagesChange]). Each unlock starts on [start]: its start page, or with the entry opened from a routine over
 * it ([errand], #169), whose saving and leaving it tells ([onErrandSaved], [onErrandLeft]).
 */
@Composable
internal fun TrackingArea(
    hub: Hub,
    pages: TrackingPages,
    onPagesChange: (TrackingPages) -> Unit,
    contentPadding: PaddingValues,
    start: TrackingPages = TrackingPages(),
    errand: TrackingPage? = null,
    onErrandSaved: () -> Unit = {},
    onErrandLeft: () -> Unit = {},
) {
    val tracking = hub.tracking
    IslandGate(
        island = tracking,
        texts = TRACKING_TEXTS,
        contentPadding = contentPadding,
        // What was open goes with the lock: the next unlock starts on [start], the start page or an entry opened from a routine.
        onLocked = { if (pages != start) onPagesChange(start) },
    ) {
        // Health Connect is read only while Tracking is open (SPEC.md §17): once as it opens, then by "Jetzt lesen".
        LaunchedEffect(tracking) { hub.trackingModules.garmin.read() }
        OpenPage(tracking, hub.trackingModules, pages, onPagesChange, contentPadding, errand, onErrandSaved, onErrandLeft)
    }
}

/**
 * The page of the open Tracking on top of [pages]. The entry opened from a routine, [errand] (#169), saved with "Fertig"
 * says so ([onErrandSaved]); left otherwise, as when it cannot be opened, [onErrandLeft].
 */
@Composable
private fun OpenPage(
    tracking: Tracking,
    modules: TrackingModules,
    pages: TrackingPages,
    onPagesChange: (TrackingPages) -> Unit,
    contentPadding: PaddingValues,
    errand: TrackingPage?,
    onErrandSaved: () -> Unit,
    onErrandLeft: () -> Unit,
) {
    val open = { page: TrackingPage -> onPagesChange(pages.open(page)) }
    val back = { onPagesChange(pages.back()) }
    val ofErrand = errand != null && pages.top == errand
    val left = if (ofErrand) onErrandLeft else back
    val saved = if (ofErrand) onErrandSaved else back
    when (val page = pages.top) {
        TrackingPage.Home -> TrackingHome(tracking, modules, contentPadding, onOpen = open)
        is TrackingPage.Morning -> MorningPage(tracking, modules, page, contentPadding, onDone = left, onSaved = saved)
        is TrackingPage.Evening -> EveningPage(tracking, modules, page, contentPadding, onOpen = open, onDone = left, onSaved = saved)
        TrackingPage.Symptoms -> SymptomsPage(tracking, modules.symptoms, contentPadding)
        TrackingPage.Medications -> MedicationsPage(tracking, modules.medications, contentPadding, onOpen = { open(TrackingPage.Medication(it)) })
        is TrackingPage.Medication -> MedicationPage(tracking, modules, page, contentPadding, onDone = back)
        TrackingPage.BaseData -> BaseDataPage(tracking, modules, contentPadding)
        TrackingPage.Garmin -> GarminPage(tracking, modules.garmin, contentPadding)
        TrackingPage.NewStandTest -> NewStandTestPage(modules.standTests, contentPadding, onStarted = { onPagesChange(pages.replaceTop(TrackingPage.StandTest(it))) })
        is TrackingPage.StandTest -> StandTestPage(tracking, modules, page.id, contentPadding)
        TrackingPage.StandTests -> StandTestsPage(tracking, modules.standTests, contentPadding, onOpen = { open(TrackingPage.StandTest(it)) })
        is TrackingPage.Event -> EventPage(tracking, modules, page, contentPadding, onDone = back)
        TrackingPage.Events -> EventsPage(tracking, modules.events, contentPadding, onOpen = { open(TrackingPage.Event(it)) })
        is TrackingPage.Exertion -> ExertionPage(tracking, modules, page, contentPadding, onDone = back)
        TrackingPage.Exertions -> ExertionsPage(tracking, modules.exertions, contentPadding, onOpen = { open(TrackingPage.Exertion(it)) })
        is TrackingPage.Episode -> EpisodePage(
            tracking,
            modules,
            page,
            contentPadding,
            onNewTrigger = { day -> open(TrackingPage.Exertion(id = null, day = day, triggerOf = page.id)) },
            onDone = back,
        )
        TrackingPage.Episodes -> EpisodesPage(tracking, modules, contentPadding, onOpen = { open(TrackingPage.Episode(it)) })
        TrackingPage.Pacing -> PacingPage(tracking, modules, contentPadding, onDone = back)
        is TrackingPage.Week -> WeekPage(tracking, modules.evaluation, page, contentPadding, onWeek = { onPagesChange(pages.replaceTop(TrackingPage.Week(it))) })
        is TrackingPage.History -> HistoryChartsPage(tracking, modules.evaluation, page, contentPadding, onRange = { onPagesChange(pages.replaceTop(TrackingPage.History(it))) })
        is TrackingPage.Hint -> HintPage(tracking, modules.evaluation, page, contentPadding, onDone = back)
        TrackingPage.Summary -> SummaryPage(tracking, modules, contentPadding)
        TrackingPage.Questionnaire -> QuestionnairePage(tracking, modules.questionnaire, contentPadding, onOpen = { open(TrackingPage.QuestionnaireResult(it)) }, onBack = back)
        is TrackingPage.QuestionnaireResult -> QuestionnaireResultPage(tracking, modules.questionnaire, page.id, contentPadding, onDone = back)
    }
}

/** What Tracking's screens call it and its password. */
internal val TRACKING_TEXTS = IslandTexts(
    setUpTitle = R.string.tracking_set_up_title,
    passwordNew = R.string.tracking_password_new,
    passwordRepeat = R.string.tracking_password_repeat,
    lockedTitle = R.string.tracking_locked_title,
    fingerprintLost = R.string.tracking_fingerprint_lost,
    fingerprintAgainText = R.string.tracking_fingerprint_again_text,
    menu = R.string.tracking_menu,
    changePassword = R.string.tracking_menu_change_password,
)

/**
 * Tracking's start page: the entries of the day a new one is for, open or done,
 * each to open, and "Nachtragen" for one of the seven days before; "+ Stehtest", "+ Ereignis", "+ Anstrengung" and "+ Episode" with the lists of them,
 * the running episodes to end and the suggestions to decide; the hints; "Monatsfragebogen fällig" or a draft to go on
 * with; and the week evaluation and the history to open.
 */
@Composable
private fun TrackingHome(tracking: Tracking, modules: TrackingModules, contentPadding: PaddingValues, onOpen: (TrackingPage) -> Unit) {
    val entries = modules.entries
    val status = rememberIslandLoad(tracking) { entries.status(entries.suggestedDay()) }
    var backfilling by remember { mutableStateOf(false) }
    var backfillDay by remember { mutableStateOf<LocalDate?>(null) }
    var choosingEvent by remember { mutableStateOf(false) }
    var choosingEpisode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxSize()
            // Outside the scrolling, so that nothing scrolls below the bars.
            .padding(contentPadding)
            .verticalScroll(rememberScrollState()),
    ) {
        if (status != null) {
            Text(
                stringResource(R.string.tracking_entries_of, status.day.numericDate()),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp)
                    .semantics { heading() },
            )
            EntryLine(R.string.tracking_morning, status.morningDone) { onOpen(TrackingPage.Morning(status.day)) }
            EntryLine(R.string.tracking_evening, status.eveningDone) { onOpen(TrackingPage.Evening(status.day)) }
            OutlinedButton(onClick = { backfilling = true }, modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.tracking_backfill))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                OutlinedButton(onClick = { onOpen(TrackingPage.NewStandTest) }) { Text(stringResource(R.string.tracking_stand_new)) }
                TextButton(onClick = { onOpen(TrackingPage.StandTests) }) { Text(stringResource(R.string.tracking_stand_list)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedButton(onClick = { choosingEvent = true }) { Text(stringResource(R.string.tracking_event_new)) }
                TextButton(onClick = { onOpen(TrackingPage.Events) }) { Text(stringResource(R.string.tracking_event_list)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                OutlinedButton(onClick = { onOpen(TrackingPage.Exertion(id = null)) }) { Text(stringResource(R.string.tracking_exertion_new)) }
                TextButton(onClick = { onOpen(TrackingPage.Exertions) }) { Text(stringResource(R.string.tracking_exertion_list)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedButton(onClick = { choosingEpisode = true }) { Text(stringResource(R.string.tracking_episode_new)) }
                TextButton(onClick = { onOpen(TrackingPage.Episodes) }) { Text(stringResource(R.string.tracking_episode_list)) }
            }
            // Open suggestions and the running episode, so that they are at hand.
            RunningEpisodes(tracking, modules, onOpen = { onOpen(TrackingPage.Episode(it)) })
            Column(Modifier.padding(16.dp)) { Suggestions(tracking, modules.exertions) }
            HomeHints(tracking, modules.evaluation, onOpen = { onOpen(TrackingPage.Hint(it)) })
            QuestionnaireLine(tracking, modules, onOpen = { onOpen(TrackingPage.Questionnaire) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                OutlinedButton(onClick = { onOpen(TrackingPage.Week(Week.of(entries.suggestedDay()).monday)) }) { Text(stringResource(R.string.tracking_week)) }
                OutlinedButton(onClick = { onOpen(TrackingPage.History(HistoryRange.Four)) }) { Text(stringResource(R.string.tracking_history)) }
            }
        }
    }
    if (choosingEvent) {
        EventKindDialog(
            tracking,
            onChosen = { kind ->
                choosingEvent = false
                scope.launch { modules.events.create(kind)?.let { onOpen(TrackingPage.Event(it)) } }
            },
            onDismiss = { choosingEvent = false },
        )
    }
    if (choosingEpisode) {
        EpisodeKindDialog(
            tracking,
            onChosen = { kind ->
                choosingEpisode = false
                scope.launch { modules.episodes.create(kind, entries.suggestedDay())?.let { onOpen(TrackingPage.Episode(it)) } }
            },
            onDismiss = { choosingEpisode = false },
        )
    }
    if (backfilling) {
        DateDialog(
            initial = entries.suggestedDay().minusDays(1).coerceAtLeast(entries.earliestDay()),
            earliest = entries.earliestDay(),
            latest = entries.today(),
            onConfirm = {
                backfilling = false
                backfillDay = it
            },
            onDismiss = { backfilling = false },
            modifier = Modifier.touchesIsland(tracking),
        )
    }
    backfillDay?.let { day ->
        AlertDialog(
            onDismissRequest = { backfillDay = null },
            title = { Text(stringResource(R.string.tracking_backfill_which, day.numericDate())) },
            confirmButton = {
                TextButton(onClick = {
                    backfillDay = null
                    onOpen(TrackingPage.Evening(day))
                }) { Text(stringResource(R.string.tracking_evening)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    backfillDay = null
                    onOpen(TrackingPage.Morning(day))
                }) { Text(stringResource(R.string.tracking_morning)) }
            },
            modifier = Modifier.touchesIsland(tracking),
        )
    }
}

/** "Monatsfragebogen fortsetzen" while a draft can be gone on with, else "fällig" once one is due; nothing otherwise. Tapped, it opens. */
@Composable
private fun QuestionnaireLine(tracking: Tracking, modules: TrackingModules, onOpen: () -> Unit) {
    val overview = rememberIslandLoad(tracking) { modules.questionnaire.overview() } ?: return
    val label = when {
        overview.draft?.stale == false -> R.string.tracking_funcap_go_on
        overview.due -> R.string.tracking_funcap_home_due
        else -> return
    }
    Text(
        stringResource(label),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** An entry of the day, [label]led, said [done] or open; tapped, it opens. */
@Composable
private fun EntryLine(@StringRes label: Int, done: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            stringResource(if (done) R.string.tracking_entry_done else R.string.tracking_entry_open),
            color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
