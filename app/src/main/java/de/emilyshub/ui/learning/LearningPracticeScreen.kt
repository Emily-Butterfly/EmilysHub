package de.emilyshub.ui.learning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.learning.ClozeSegment
import de.emilyshub.learning.ClozeText
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningAnswerRecord
import de.emilyshub.learning.LearningPrompt
import de.emilyshub.learning.LearningSelection
import de.emilyshub.learningcore.LearningRandom
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.learningcore.RoundSession
import de.emilyshub.learningcore.SequenceEvaluation
import de.emilyshub.learningcore.SequenceEvaluator
import de.emilyshub.learningcore.generator.MiniSeriesSession
import de.emilyshub.ui.launchNow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Practice **Runde** screen for **Lernen** (#197, #208), powered by [RoundSession] from `learningcore`:
 * supports Aufdecken, Eintippen, rule-based generator mini-series (Worked Examples + 3–5 tasks),
 * 1-step Rückgängig, Stift "Karte ändern", "Nicht gewusste üben", small rounds ("5 Teilfragen"), and Schontag.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun LearningPracticeScreen(
    learning: Learning,
    day: Day,
    subjectId: Long?,
    selection: LearningSelection? = null,
    options: RoundOptions = RoundOptions.Default,
    random: LearningRandom = LearningRandom.System,
    onEditCard: (Long) -> Unit,
    onPractiseMissed: () -> Unit,
    onBack: () -> Unit,
) {
    var session by rememberSaveable(subjectId, selection, options) {
        mutableStateOf(RoundSession<Long, LearningPrompt, LearningAnswerRecord>(options = options))
    }
    var typingMode by rememberSaveable { mutableStateOf(false) }
    var revealed by rememberSaveable(session.step) { mutableStateOf(false) }
    var typed by rememberSaveable(session.step) { mutableStateOf("") }
    var typedMatches by rememberSaveable(session.step) { mutableStateOf<Boolean?>(null) }
    var sequenceSelectedIds by rememberSaveable(session.step) { mutableStateOf(emptyList<Int>()) }
    var sequenceEvaluation by rememberSaveable(session.step) { mutableStateOf<SequenceEvaluation?>(null) }

    val today by remember(day) { day.dates() }.collectAsState(initial = day.today())
    val rawRoundData by remember(learning, day, subjectId, selection) {
        day.dates().flatMapLatest { d ->
            learning.observeRound(subjectId, selection, d)
        }
    }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    val data = remember(rawRoundData, session.round.asked) {
        rawRoundData?.forAsked(session.round.asked)
    }
    LaunchedEffect(data?.remaining, data?.doneToday, session.onItsWay) {
        if (data != null) {
            session = session.settledBy(data.remaining, data.doneToday, LearningPrompt::key, LearningPrompt::demand)
        }
    }

    val shown = remember(data, session) {
        data?.let { session.shown(it.remaining, it.doneToday, LearningPrompt::key, LearningPrompt::demand) }
    }
    val position = remember(data, session) {
        data?.let { session.position(it.remaining, it.doneToday, LearningPrompt::key, LearningPrompt::demand) }
    }

    val titleText = when {
        !data?.selectionTitle.isNullOrEmpty() -> data.selectionTitle
        else -> data?.subject?.name.orEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(titleText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (shown != null && position != null && position.second > 0) {
                            Text(
                                text = stringResource(R.string.learning_practice_position, position.first, position.second),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (shown != null && !shown.isGenerator) {
                        if (!shown.isImageOcclusion && !shown.isSequence) {
                            TextButton(onClick = { typingMode = !typingMode }) {
                                Text(
                                    stringResource(
                                        if (typingMode) {
                                            R.string.learning_practice_mode_reveal
                                        } else {
                                            R.string.learning_practice_mode_type
                                        },
                                    ),
                                )
                            }
                        }
                        IconButton(onClick = { onEditCard(shown.card.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.learning_card_edit))
                        }
                    }
                    if (session.canTakeBack && data != null) {
                        IconButton(
                            onClick = {
                                val last = session.last ?: return@IconButton
                                val item = (data.remaining + data.doneToday)
                                    .firstOrNull { it.key == last.record.subquestionId }
                                    ?: return@IconButton
                                session = session.takingBack { item }
                                scope.launchNow {
                                    learning.undoAnswer(last.record)
                                    session = session.takenBack()
                                }
                            },
                        ) {
                            Icon(
                                UndoIcon,
                                contentDescription = stringResource(R.string.learning_practice_undo),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            data == null -> Unit
            shown == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val askedAny = session.round.asked.isNotEmpty() || data.balance.known + data.balance.again > 0
                    Text(
                        text = stringResource(
                            if (askedAny) R.string.learning_practice_done_title else R.string.learning_practice_empty,
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (askedAny) {
                        Text(
                            text = stringResource(
                                R.string.learning_practice_balance,
                                data.balance.known,
                                data.balance.again,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (subjectId != null && data.missedOpenCount > 0 && selection != LearningSelection.Missed) {
                        OutlinedButton(onClick = onPractiseMissed) {
                            Text(stringResource(R.string.learning_practise_missed, data.missedOpenCount))
                        }
                    }
                    Button(onClick = onBack) {
                        Text(stringResource(R.string.learning_practice_finish))
                    }
                }
            }
            shown.isGenerator && shown.generatorRule != null -> {
                val rule = shown.generatorRule!!
                val intervals = remember(shown.subquestion, today) { shown.subquestion.plan.intervals(today) }
                var miniSeries by remember(session.step, shown.key) {
                    mutableStateOf(
                        MiniSeriesSession.start(
                            rule = rule,
                            random = random,
                            isFirstStart = shown.subquestion.plan.isNew,
                        ),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    GeneratorMiniSeriesContent(
                        session = miniSeries,
                        intervals = intervals,
                        ratingEnabled = session.idle,
                        onSessionChange = { miniSeries = it },
                        onRate = { rating ->
                            session = session.answering(shown)
                            scope.launchNow {
                                val record = learning.answer(shown.key, rating, inWorkload = selection == null)
                                session = session.answered(shown.key, rating, record)
                            }
                        },
                    )
                }
            }
            else -> {
                val intervals = remember(shown.subquestion, today) { shown.subquestion.plan.intervals(today) }
                val sequenceCard = shown.sequenceCard
                val shuffledSequence = remember(session.step, shown.key, sequenceCard) {
                    sequenceCard?.shuffled(random).orEmpty()
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (shown.isSequence && sequenceCard != null) {
                                if (sequenceCard.prompt.isNotBlank()) {
                                    Text(
                                        text = sequenceCard.prompt,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                SequenceOrderBoard(
                                    shuffledItems = shuffledSequence,
                                    selectedIds = sequenceSelectedIds,
                                    evaluation = sequenceEvaluation,
                                    expectedSteps = sequenceCard.steps,
                                    onTapAvailable = { item ->
                                        if (item.id !in sequenceSelectedIds) {
                                            sequenceSelectedIds = sequenceSelectedIds + item.id
                                        }
                                    },
                                    onTapSelected = { id ->
                                        sequenceSelectedIds = sequenceSelectedIds.filterNot { it == id }
                                    },
                                    onMoveSelected = { from, to ->
                                        if (from in sequenceSelectedIds.indices && to in sequenceSelectedIds.indices) {
                                            sequenceSelectedIds = sequenceSelectedIds.toMutableList().also {
                                                val moved = it.removeAt(from)
                                                it.add(to, moved)
                                            }
                                        }
                                    },
                                    onReset = { sequenceSelectedIds = emptyList() },
                                )
                                if (revealed) {
                                    if (shown.card.note.isNotEmpty()) {
                                        Text(
                                            text = shown.card.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val provenance = listOf(shown.card.source, shown.card.edition)
                                        .filter { it.isNotEmpty() }
                                        .joinToString(" · ")
                                    if (provenance.isNotEmpty()) {
                                        Text(
                                            text = provenance,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else if (shown.isImageOcclusion) {
                                val occlusions = remember(shown.card.occlusionJson) { shown.occlusions }
                                if (shown.card.text.isNotBlank()) {
                                    Text(
                                        text = shown.card.text,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                val imgId = shown.card.imageId
                                if (imgId != null) {
                                    LearningImageOcclusionPracticeView(
                                        learning = learning,
                                        imageId = imgId,
                                        rects = occlusions,
                                        activeGroup = shown.subquestion.subquestionKey,
                                        revealed = revealed,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.learning_image_missing),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (revealed) {
                                    val labels = occlusions
                                        .filter { it.group == shown.subquestion.subquestionKey && it.label.isNotBlank() }
                                        .joinToString(", ") { it.label }
                                    if (labels.isNotEmpty()) {
                                        Text(
                                            text = labels,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    if (shown.card.note.isNotEmpty()) {
                                        Text(
                                            text = shown.card.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val provenance = listOf(shown.card.source, shown.card.edition)
                                        .filter { it.isNotEmpty() }
                                        .joinToString(" · ")
                                    if (provenance.isNotEmpty()) {
                                        Text(
                                            text = provenance,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else if (!revealed) {
                                val promptText = remember(shown.card.text, shown.subquestion.subquestionKey) {
                                    shown.promptText
                                }
                                Text(
                                    text = promptText,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            } else {
                                val highlight = MaterialTheme.colorScheme.primary
                                val revealedSegments = remember(shown.card.text, shown.subquestion.subquestionKey) {
                                    shown.revealedSegments
                                }
                                val annotated = remember(revealedSegments, highlight) {
                                    buildAnnotatedString {
                                        for (segment in revealedSegments) {
                                            when (segment) {
                                                is ClozeSegment.Plain -> append(segment.text)
                                                is ClozeSegment.Answer -> withStyle(
                                                    SpanStyle(color = highlight, fontWeight = FontWeight.Bold),
                                                ) {
                                                    append(segment.text)
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                typedMatches?.let { matches ->
                                    Text(
                                        text = stringResource(
                                            if (matches) R.string.learning_practice_typed_right else R.string.learning_practice_typed_wrong,
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (matches) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (shown.card.note.isNotEmpty()) {
                                    Text(
                                        text = shown.card.note,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val provenance = listOf(shown.card.source, shown.card.edition)
                                    .filter { it.isNotEmpty() }
                                    .joinToString(" · ")
                                if (provenance.isNotEmpty()) {
                                    Text(
                                        text = provenance,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (!revealed) {
                        if (shown.isSequence && sequenceCard != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        sequenceEvaluation = SequenceEvaluator.evaluate(sequenceCard.steps, emptyList<String>())
                                        revealed = true
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(R.string.learning_practice_reveal))
                                }
                                Button(
                                    onClick = {
                                        val byId = shuffledSequence.associateBy { it.id }
                                        val selectedItems = sequenceSelectedIds.mapNotNull { byId[it] }
                                        sequenceEvaluation = SequenceEvaluator.evaluate(sequenceCard.steps, selectedItems)
                                        revealed = true
                                    },
                                    enabled = sequenceSelectedIds.size == sequenceCard.steps.size,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(R.string.learning_practice_check))
                                }
                            }
                        } else if (typingMode && !shown.isImageOcclusion) {
                            OutlinedTextField(
                                value = typed,
                                onValueChange = { typed = it },
                                label = { Text(stringResource(R.string.learning_practice_type_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    typedMatches = ClozeText.checkTyped(typed, shown.answers)
                                    revealed = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.learning_practice_check))
                            }
                        } else {
                            Button(
                                onClick = { revealed = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.learning_practice_reveal))
                            }
                        }
                    } else {
                        val suggestedRating = sequenceEvaluation?.suggestedRating
                        Spacer(Modifier.weight(1f, fill = false))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            RatingButton(
                                label = stringResource(R.string.learning_rating_again),
                                days = intervals[Rating.Again] ?: 1,
                                enabled = session.idle,
                                suggested = suggestedRating == Rating.Again,
                                isAgain = true,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    session = session.answering(shown)
                                    scope.launchNow {
                                        val record = learning.answer(shown.key, Rating.Again, inWorkload = selection == null)
                                        session = session.answered(shown.key, Rating.Again, record)
                                    }
                                },
                            )
                            RatingButton(
                                label = stringResource(R.string.learning_rating_hard),
                                days = intervals[Rating.Hard] ?: 1,
                                enabled = session.idle,
                                suggested = suggestedRating == Rating.Hard,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    session = session.answering(shown)
                                    scope.launchNow {
                                        val record = learning.answer(shown.key, Rating.Hard, inWorkload = selection == null)
                                        session = session.answered(shown.key, Rating.Hard, record)
                                    }
                                },
                            )
                            RatingButton(
                                label = stringResource(R.string.learning_rating_good),
                                days = intervals[Rating.Good] ?: 1,
                                enabled = session.idle,
                                suggested = suggestedRating == Rating.Good,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    session = session.answering(shown)
                                    scope.launchNow {
                                        val record = learning.answer(shown.key, Rating.Good, inWorkload = selection == null)
                                        session = session.answered(shown.key, Rating.Good, record)
                                    }
                                },
                            )
                            RatingButton(
                                label = stringResource(R.string.learning_rating_easy),
                                days = intervals[Rating.Easy] ?: 1,
                                enabled = session.idle,
                                suggested = suggestedRating == Rating.Easy,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    session = session.answering(shown)
                                    scope.launchNow {
                                        val record = learning.answer(shown.key, Rating.Easy, inWorkload = selection == null)
                                        session = session.answered(shown.key, Rating.Easy, record)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingButton(
    label: String,
    days: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    suggested: Boolean = false,
    isAgain: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = when {
        suggested && isAgain -> ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        )
        suggested -> ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
        else -> ButtonDefaults.filledTonalButtonColors()
    }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = stringResource(R.string.learning_interval_days, days),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private val UndoIcon: ImageVector
    get() = materialIcon(name = "AutoMirrored.Filled.Undo", autoMirror = true) {
        materialPath {
            moveTo(12.5f, 8f)
            curveToRelative(-2.65f, 0f, -5.05f, 0.99f, -6.9f, 2.6f)
            lineTo(2f, 7f)
            verticalLineToRelative(9f)
            horizontalLineToRelative(9f)
            lineToRelative(-3.62f, -3.62f)
            curveToRelative(1.39f, -1.16f, 3.16f, -1.88f, 5.12f, -1.88f)
            curveToRelative(3.54f, 0f, 6.55f, 2.31f, 7.6f, 5.5f)
            lineToRelative(2.37f, -0.78f)
            curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f)
            close()
        }
    }
