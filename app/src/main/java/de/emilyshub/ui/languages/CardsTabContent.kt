package de.emilyshub.ui.languages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.languages.Answering
import de.emilyshub.languages.CardFile
import de.emilyshub.languages.CardRow
import de.emilyshub.languages.CardsTab
import de.emilyshub.languages.DailyLimits
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.Language
import de.emilyshub.languages.Listening
import de.emilyshub.languages.VocabFile
import de.emilyshub.languages.VowelMarksHidden
import de.emilyshub.speech.Speech
import de.emilyshub.ui.ChoiceChip
import de.emilyshub.ui.DirectedBy
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.numericDate
import de.emilyshub.ui.plusFabSpace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The tab Karten of a language (SPEC.md §15): all its cards by front, each with when it is due next and whether it is
 * "sicher", shown for one topic only if one is chosen ([topicFilter], [onTopicFilterChange]), and only those a search
 * typed finds (#107), with how many it shows of how many (#144); tapped, a card opens in its editor ([onOpenCard]).
 * One that hakt is marked so, in the error colour, and while there are such, "Hakt" beside the topics shows only them
 * (#149).
 * Atop, how many are due today with "Üben" ([onPractice]), or that today's are done, as on the start page, while the
 * language is not archived. Its menu sets how many new cards a day takes, whether the practice asks for the answer
 * uncovered or typed (#153), once a card of the language has vowel marks when the question leaves them out: never,
 * for sure cards or always (#154, #174), while a voice of [speech] without network is chosen for it whether the
 * practice reads or listens, and how slow "Langsamer" reads then (#175),
 * whether its cards show their Wurzel ("Wurzeln", #172), which the search then finds them by, and imports cards from a text file picked in Android's file dialog, after a preview.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun CardsTabContent(
    flashcards: Flashcards,
    day: Day,
    languageId: Long,
    topicFilter: Long?,
    onTopicFilterChange: (Long?) -> Unit,
    onOpenCard: (Long) -> Unit,
    onPractice: () -> Unit,
    onPractiseMissed: () -> Unit = {},
    speech: Speech? = null,
) {
    val tab by remember(flashcards, languageId) { flashcards.tab(languageId) }.collectAsState(initial = null)
    val answering by remember(flashcards, languageId) { flashcards.answering(languageId) }.collectAsState(initial = Answering())
    // The phone's voices without network, for the Hör-Abfrage (#175): asked only once a voice is chosen.
    val voices = if (speech != null && answering.voice != null) rememberOfflineVoices(speech) else null
    val hasAnyAudio by remember(flashcards, languageId) { flashcards.observeHasAnyAudio(languageId) }.collectAsState(initial = false)
    val today by remember(day) { day.dates() }.collectAsState(initial = day.today())
    val workload by remember(flashcards, day, languageId) { day.dates().flatMapLatest { flashcards.workloads.of(languageId, it) } }
        .collectAsState(initial = null)
    // The ways not known today, to practise once the day's are done (#166).
    val missed by remember(flashcards, day, languageId) { day.dates().flatMapLatest { flashcards.missed(it) }.map { it[languageId]?.open?.size ?: 0 } }
        .collectAsState(initial = 0)
    var query by rememberSaveable { mutableStateOf("") }
    // Only the cards that hakt (#149), in the place of a topic.
    var stuckOnly by rememberSaveable { mutableStateOf(false) }
    var settingNew by rememberSaveable { mutableStateOf(false) }
    var settingAnswering by rememberSaveable { mutableStateOf(false) }
    var settingVowelMarks by rememberSaveable { mutableStateOf(false) }
    var settingListening by rememberSaveable { mutableStateOf(false) }
    var settingListeningInput by rememberSaveable { mutableStateOf(false) }
    var settingSlower by rememberSaveable { mutableStateOf(false) }
    var settingLimit by rememberSaveable { mutableStateOf(false) }
    // The Protokoll being exported (#178).
    var exportingLog by rememberSaveable { mutableStateOf(false) }
    // A file picked and read, to look at before its cards are made; not kept past the screen.
    var picked by remember { mutableStateOf<CardFile?>(null) }
    val scope = rememberCoroutineScope()
    // A Vokabeldatei (or workspace folder) picked and read, to look at before it is taken over (#165); not kept past the screen.
    var pickedVocabs by remember { mutableStateOf<VocabFile?>(null) }
    var pickedVocabFolder by remember { mutableStateOf<String?>(null) }
    // A file of cards; one that holds a Vokabeldatei is taken for one, so that either way to pick it leads there.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launchNow {
                when (val vocabs = flashcards.readVocabFile(uri.toString())) {
                    VocabFile.NotVocabFile -> picked = flashcards.readFile(uri.toString())
                    else -> {
                        pickedVocabFolder = null
                        pickedVocabs = vocabs
                    }
                }
            }
        }
    }
    val pickVocabs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launchNow {
                pickedVocabFolder = null
                pickedVocabs = flashcards.readVocabFile(uri.toString())
            }
        }
    }
    val pickVocabFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val address = uri.toString()
            scope.launchNow {
                pickedVocabFolder = address
                pickedVocabs = flashcards.readVocabFolder(address)
            }
        }
    }
    // The Vokabeldatei picked to write the Lernstand into (#173), by its address.
    var progressSource by rememberSaveable { mutableStateOf<String?>(null) }
    val pickProgress = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) progressSource = uri.toString()
    }
    val shown = tab ?: return

    // One deleted meanwhile filters no more; none hakt any more, neither does that filter.
    val anyStuck = shown.cards.any { it.stuck }
    val stuckFilter = stuckOnly && anyStuck
    val filter = shown.topics.find { it.id == topicFilter }.takeUnless { stuckFilter }
    val cards = when {
        stuckFilter -> shown.cards.filter { it.stuck }
        filter != null -> shown.cards.filter { it.card.topicId == filter.id }
        else -> shown.cards
    }.filter { it.matches(query, roots = shown.roots) }
    val chooseTopic = { topicId: Long? ->
        stuckOnly = false
        onTopicFilterChange(topicId)
    }
    LazyColumn(contentPadding = PaddingValues().plusFabSpace()) {
        item(key = "bar") {
            Row(
                Modifier.padding(start = 8.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (shown.topics.isNotEmpty() || anyStuck) {
                        ChoiceChip(stringResource(R.string.cards_all_topics), chosen = filter == null && !stuckFilter) { chooseTopic(null) }
                        shown.topics.forEach { topic -> ChoiceChip(topic.name, chosen = filter?.id == topic.id) { chooseTopic(topic.id) } }
                    }
                    if (anyStuck) {
                        ChoiceChip(stringResource(R.string.cards_stuck_filter), chosen = stuckFilter) {
                            // In the place of the topic, which does not come back once none hakt any more.
                            onTopicFilterChange(null)
                            stuckOnly = true
                        }
                    }
                }
                CardsMenu(
                    shown,
                    typed = answering.typed,
                    // Offered once a card has them to leave out; also while left out, to be shown again.
                    vowelMarksHidden = answering.vowelMarksHidden.takeIf {
                        it != VowelMarksHidden.Never || shown.cards.any { row -> InputText.hasVowelMarks(row.card.front) }
                    },
                    onSetVowelMarks = { settingVowelMarks = true },
                    // While its voice is on the phone or any card has imported audio; otherwise the practice reads (#175).
                    listening = answering.listening.takeIf { Listening.offered(answering.voice, voices.orEmpty(), hasAudio = hasAnyAudio) },
                    slowerPercent = answering.slowerPercent,
                    listeningTarget = answering.listeningTarget,
                    listeningStrictMarks = answering.listeningStrictMarks,
                    onSetListening = { settingListening = true },
                    onSetListeningInput = { settingListeningInput = true },
                    onSetSlower = { settingSlower = true },
                    onRoots = { roots -> scope.launchNow { flashcards.setRootsShown(languageId, roots) } },
                    onSetNew = { settingNew = true },
                    onSetLimit = { settingLimit = true },
                    onSetAnswering = { settingAnswering = true },
                    onImport = { pick.launch(CARD_FILE_TYPES) },
                    // Known by what it holds, not its name: "vokabeln.json.txt" reads as one too.
                    onSyncVocabs = { pickVocabs.launch(VOCAB_FILE_TYPES) },
                    onSyncVocabFolder = { pickVocabFolder.launch(null) },
                    onExportLog = { exportingLog = true },
                    onWriteProgress = { pickProgress.launch(VOCAB_FILE_TYPES) },
                )
            }
        }
        val practice = workload
        if (shown.cards.isNotEmpty() && practice != null) {
            item(key = "practice") {
                WorkloadLine(
                    practice,
                    onPractice,
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    missed = missed,
                    onPractiseMissed = onPractiseMissed,
                )
            }
        }
        if (shown.cards.isNotEmpty()) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.cards_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        if (cards.isNotEmpty()) {
            item(key = "count") {
                val total = shown.cards.size
                Text(
                    if (cards.size == total) {
                        pluralStringResource(R.plurals.cards_count, total, total)
                    } else {
                        pluralStringResource(R.plurals.cards_count_of, total, cards.size, total)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        when {
            shown.cards.isEmpty() -> item(key = "empty") { PlaceholderScreen(stringResource(R.string.cards_empty), PaddingValues()) }
            cards.isEmpty() && query.isNotBlank() -> item(key = "none") {
                Text(
                    stringResource(R.string.cards_search_none, query.trim()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            cards.isEmpty() && filter != null -> item(key = "none") {
                Text(
                    stringResource(R.string.cards_filtered_empty, filter.name),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(cards, key = { it.card.id }) { row -> CardLine(row, today, onClick = { onOpenCard(row.card.id) }) }
    }

    when (val file = picked) {
        null -> Unit
        is CardFile.Read if file.cards.isNotEmpty() ->
            CardFilePreviewDialog(flashcards, languageId, file, shown.topics, onDismiss = { picked = null })
        else -> CardFileRefusedDialog(file, onDismiss = { picked = null })
    }
    if (exportingLog) ReviewLogExportDialog(flashcards, languageId, today, onDone = { exportingLog = false })
    progressSource?.let { source -> VocabProgressDialog(flashcards, languageId, source, onDone = { progressSource = null }) }
    when (val file = pickedVocabs) {
        null -> Unit
        is VocabFile.Read if file.vocabs.isNotEmpty() -> VocabFilePreviewDialog(
            flashcards,
            languageId,
            file,
            onDismiss = {
                pickedVocabs = null
                pickedVocabFolder = null
            },
            folderAddress = pickedVocabFolder,
        )
        else -> VocabFileRefusedDialog(
            file,
            onDismiss = {
                pickedVocabs = null
                pickedVocabFolder = null
            },
        )
    }

    if (settingNew) {
        NewPerDayDialog(
            current = shown.newPerDay,
            onConfirm = { count ->
                settingNew = false
                scope.launchNow { flashcards.setNewPerDay(languageId, count) }
            },
            onDismiss = { settingNew = false },
        )
    }
    if (settingLimit) {
        LimitDialog(
            title = R.string.cards_limit,
            text = R.string.cards_limit_text,
            current = shown.dailyLimit,
            range = DailyLimits.PER_LANGUAGE,
            onConfirm = { limit ->
                settingLimit = false
                scope.launchNow { flashcards.setDailyLimit(languageId, limit) }
            },
            onDismiss = { settingLimit = false },
        )
    }
    if (settingAnswering) {
        AnsweringDialog(
            typed = answering.typed,
            onChoose = { typed ->
                settingAnswering = false
                scope.launchNow { flashcards.setTypedAnswers(languageId, typed) }
            },
            onDismiss = { settingAnswering = false },
        )
    }
    if (settingVowelMarks) {
        VowelMarksDialog(
            hidden = answering.vowelMarksHidden,
            onChoose = { hidden ->
                settingVowelMarks = false
                scope.launchNow { flashcards.setVowelMarksHidden(languageId, hidden) }
            },
            onDismiss = { settingVowelMarks = false },
        )
    }
    if (settingListening) {
        ListeningDialog(
            listening = answering.listening,
            onChoose = { listening ->
                settingListening = false
                scope.launchNow { flashcards.setListening(languageId, listening) }
            },
            onDismiss = { settingListening = false },
        )
    }
    if (settingListeningInput) {
        ListeningInputDialog(
            target = answering.listeningTarget,
            strictMarks = answering.listeningStrictMarks,
            onChoose = { target, strictMarks ->
                settingListeningInput = false
                scope.launchNow { flashcards.setListeningInput(languageId, target, strictMarks) }
            },
            onDismiss = { settingListeningInput = false },
        )
    }
    if (settingSlower) {
        SlowerDialog(
            percent = answering.slowerPercent,
            onChoose = { percent ->
                settingSlower = false
                scope.launchNow { flashcards.setSlowerPercent(languageId, percent) }
            },
            onDismiss = { settingSlower = false },
        )
    }
}

/**
 * A card on three lines, each the whole width (#144): its front, its back, and beneath them small when it is due next
 * ("fällig heute" in the primary colour), "neu" while never asked one of its ways, "sicher" if it is, its topic, and
 * "hakt" in the error colour if it does (#149).
 */
@Composable
private fun CardLine(row: CardRow, today: LocalDate, onClick: () -> Unit) {
    val card = row.card
    // Asked both ways, the sooner of its two (#141).
    val next = row.nextDue
    val dueToday = next != null && !next.isAfter(today)
    val due = when {
        dueToday -> stringResource(R.string.card_due_today)
        // New one way, it may come before the other is due.
        row.newAnyWay || next == null -> stringResource(R.string.card_new_mark)
        else -> stringResource(R.string.card_due_on, next.numericDate())
    }
    val rest = listOfNotNull(
        stringResource(R.string.card_cloze_mark).takeIf { card.kind == de.emilyshub.languages.CardKind.Cloze },
        stringResource(R.string.card_sure).takeIf { row.sure },
        row.topic?.name,
    )
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val stuck = stringResource(R.string.card_stuck_mark)
    val details = buildAnnotatedString {
        if (dueToday) withStyle(SpanStyle(color = primary)) { append(due) } else append(due)
        rest.forEach { append(" · $it") }
        if (row.stuck) {
            append(" · ")
            withStyle(SpanStyle(color = error)) { append(stuck) }
        }
    }
    ListItem(
        // Each side at the right if it is written right to left, as in the notes; the details in the app's direction.
        headlineContent = { DirectedLine(card.displayFront, maxLines = 2) },
        supportingContent = {
            Column {
                if (card.back.isNotEmpty()) DirectedLine(card.back, maxLines = 1)
                Text(details, style = MaterialTheme.typography.labelMedium)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider()
}

/** [text] on a line of its own, from the right if it is written right to left. */
@Composable
private fun DirectedLine(text: String, maxLines: Int) {
    DirectedBy(text) {
        Box(Modifier.fillMaxWidth()) { Text(text, maxLines = maxLines, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * The menu of the tab: how many new cards a day takes, how many ways a day's workload asks at most (#156), whether the practice asks for the answer [typed] (#153), whether
 * the question leaves out the vowel marks, as [vowelMarksHidden] says, chosen in a dialog ([onSetVowelMarks]) and not
 * offered while it is none (#154, #174), whether the practice reads or listens, as [listening] says ([onSetListening]),
 * and the rate of "Langsamer", [slowerPercent] ([onSetSlower]), both not offered while [listening] is none (#175), whether its cards show their Wurzel, ticked as [CardsTab.roots] says ([onRoots], #172), cards from a file of
 * the phone ([onImport]), a Vokabeldatei to take over ([onSyncVocabs], #165), the Protokoll of its answers to save
 * as a file ([onExportLog], #178), and the Lernstand to write into a Vokabeldatei ([onWriteProgress], #173).
 */
@Composable
private fun CardsMenu(
    tab: CardsTab,
    typed: Boolean,
    vowelMarksHidden: VowelMarksHidden?,
    onSetVowelMarks: () -> Unit,
    listening: Boolean?,
    slowerPercent: Int,
    listeningTarget: Boolean,
    listeningStrictMarks: Boolean,
    onSetListening: () -> Unit,
    onSetListeningInput: () -> Unit,
    onSetSlower: () -> Unit,
    onRoots: (Boolean) -> Unit,
    onSetNew: () -> Unit,
    onSetLimit: () -> Unit,
    onSetAnswering: () -> Unit,
    onImport: () -> Unit,
    onSyncVocabs: () -> Unit,
    onSyncVocabFolder: () -> Unit,
    onExportLog: () -> Unit,
    onWriteProgress: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cards_menu))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cards_new_per_day_value, tab.newPerDay)) },
                onClick = {
                    expanded = false
                    onSetNew()
                },
            )
            DropdownMenuItem(
                text = { Text(tab.dailyLimit?.let { stringResource(R.string.cards_limit_value, it) } ?: stringResource(R.string.cards_limit_none_value)) },
                onClick = {
                    expanded = false
                    onSetLimit()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (typed) R.string.cards_answering_typed_value else R.string.cards_answering_reveal_value)) },
                onClick = {
                    expanded = false
                    onSetAnswering()
                },
            )
            vowelMarksHidden?.let { hidden ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cards_hide_vowel_marks_value, stringResource(vowelMarksLabel(hidden)))) },
                    onClick = {
                        expanded = false
                        onSetVowelMarks()
                    },
                )
            }
            listening?.let { listened ->
                DropdownMenuItem(
                    text = { Text(stringResource(if (listened) R.string.cards_listening_listen_value else R.string.cards_listening_read_value)) },
                    onClick = {
                        expanded = false
                        onSetListening()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cards_slower_value, slowerPercent)) },
                    onClick = {
                        expanded = false
                        onSetSlower()
                    },
                )
                if (listened) {
                    val inputLabel = when {
                        listeningTarget && listeningStrictMarks -> R.string.cards_listening_input_target_strict_value
                        listeningTarget -> R.string.cards_listening_input_target_value
                        else -> R.string.cards_listening_input_meaning_value
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(inputLabel)) },
                        onClick = {
                            expanded = false
                            onSetListeningInput()
                        },
                    )
                }
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cards_roots)) },
                trailingIcon = { Checkbox(checked = tab.roots, onCheckedChange = null) },
                onClick = {
                    expanded = false
                    onRoots(!tab.roots)
                },
                modifier = Modifier.semantics { toggleableState = ToggleableState(tab.roots) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cards_import)) },
                onClick = {
                    expanded = false
                    onImport()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.vocab_file_sync)) },
                onClick = {
                    expanded = false
                    onSyncVocabs()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.vocab_folder_sync)) },
                onClick = {
                    expanded = false
                    onSyncVocabFolder()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.review_log_export)) },
                onClick = {
                    expanded = false
                    onExportLog()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.vocab_progress_write)) },
                onClick = {
                    expanded = false
                    onWriteProgress()
                },
            )
        }
    }
}

/**
 * Asks for a limit of the day's workloads (#156), of [title] and [text]: "Ohne Grenze", or a number of [range] in steps
 * of [LIMIT_STEP], from [current]; [onConfirm] gives none for no limit.
 */
@Composable
internal fun LimitDialog(title: Int, text: Int, current: Int?, range: IntRange, onConfirm: (Int?) -> Unit, onDismiss: () -> Unit) {
    var limited by rememberSaveable { mutableStateOf(current != null) }
    var value by rememberSaveable { mutableFloatStateOf((current ?: range.first).toFloat()) }
    val chosen = (value.roundToInt() / LIMIT_STEP * LIMIT_STEP).coerceIn(range)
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
                        steps = (range.last - range.first) / LIMIT_STEP - 1,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen.takeIf { limited }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The steps a limit is chosen in. */
private const val LIMIT_STEP = 10

/** Asks whether the practice of the language uncovers the answer or asks for it [typed] (#153), in all its ways. */
@Composable
private fun AnsweringDialog(typed: Boolean, onChoose: (Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_answering)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.cards_answering_text), modifier = Modifier.padding(bottom = 8.dp))
                RadioOption(stringResource(R.string.cards_answering_reveal), selected = !typed) { onChoose(false) }
                RadioOption(stringResource(R.string.cards_answering_typed), selected = typed) { onChoose(true) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Asks when the question of the language leaves out the vowel marks (#154, #174), from [hidden]: never, for sure cards
 * (a way planned [Card.SURE_DAYS] days or more ahead last) or always.
 */
@Composable
private fun VowelMarksDialog(hidden: VowelMarksHidden, onChoose: (VowelMarksHidden) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_hide_vowel_marks)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.cards_hide_vowel_marks_text), modifier = Modifier.padding(bottom = 8.dp))
                VowelMarksHidden.entries.forEach { choice ->
                    RadioOption(stringResource(vowelMarksOption(choice)), selected = choice == hidden) { onChoose(choice) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks whether the practice of the language reads its cards or, the Hör-Abfrage, [listening] to them (#175). */
@Composable
private fun ListeningDialog(listening: Boolean, onChoose: (Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_listening)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.cards_listening_text), modifier = Modifier.padding(bottom = 8.dp))
                RadioOption(stringResource(R.string.cards_listening_read), selected = !listening) { onChoose(false) }
                RadioOption(stringResource(R.string.cards_listening_listen), selected = listening) { onChoose(true) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Asks whether the Hör-Abfrage expects the German meaning or the heard target language typed (with or without
 * strict vowel marks & Shadda, #203).
 */
@Composable
private fun ListeningInputDialog(
    target: Boolean,
    strictMarks: Boolean,
    onChoose: (target: Boolean, strictMarks: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_listening_input)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.cards_listening_input_text), modifier = Modifier.padding(bottom = 8.dp))
                RadioOption(stringResource(R.string.cards_listening_input_meaning), selected = !target) {
                    onChoose(false, false)
                }
                RadioOption(stringResource(R.string.cards_listening_input_target), selected = target && !strictMarks) {
                    onChoose(true, false)
                }
                RadioOption(stringResource(R.string.cards_listening_input_target_strict), selected = target && strictMarks) {
                    onChoose(true, true)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks how slow "Langsamer" reads in the Hör-Abfrage (#175), of [Listening.SLOWER], from [percent]. */
@Composable
private fun SlowerDialog(percent: Int, onChoose: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_slower)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.cards_slower_text), modifier = Modifier.padding(bottom = 8.dp))
                Listening.SLOWER.forEach { step ->
                    RadioOption(stringResource(R.string.cards_slower_option, step), selected = step == percent) { onChoose(step) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** How the menu names [hidden], after "Vokalzeichen ausblenden:". */
private fun vowelMarksLabel(hidden: VowelMarksHidden) = when (hidden) {
    VowelMarksHidden.Never -> R.string.cards_hide_vowel_marks_never_value
    VowelMarksHidden.WhenSure -> R.string.cards_hide_vowel_marks_when_sure_value
    VowelMarksHidden.Always -> R.string.cards_hide_vowel_marks_always_value
}

/** How the dialog offers [choice]. */
private fun vowelMarksOption(choice: VowelMarksHidden) = when (choice) {
    VowelMarksHidden.Never -> R.string.cards_hide_vowel_marks_never
    VowelMarksHidden.WhenSure -> R.string.cards_hide_vowel_marks_when_sure
    VowelMarksHidden.Always -> R.string.cards_hide_vowel_marks_always
}

/** Asks how many new cards a day takes, from [current], within [Language.NEW_CARDS]. */
@Composable
private fun NewPerDayDialog(current: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableFloatStateOf(current.toFloat()) }
    val range = Language.NEW_CARDS
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cards_new_per_day)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cards_new_per_day_text))
                Text(stringResource(R.string.cards_new_per_day_value, value.roundToInt()), style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    steps = range.last - range.first - 1,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(value.roundToInt()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** What the file dialog offers for a file of cards: text, and JSON as a Vokabeldatei is one (#165). */
private val CARD_FILE_TYPES = arrayOf("text/*", "application/json", "application/octet-stream")

/**
 * What the file dialog offers for a Vokabeldatei (#165): JSON, text ("vokabeln.json.txt") and files of a type unknown,
 * and all else besides; what it holds tells whether it is one.
 */
private val VOCAB_FILE_TYPES = arrayOf("application/json", "text/*", "application/octet-stream", "*/*")
