package de.emilyshub.ui.languages

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.Locale as ComposeLocale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.languages.Answering
import de.emilyshub.languages.AnswerChips
import de.emilyshub.languages.Asking
import de.emilyshub.languages.CardSelection
import de.emilyshub.languages.Listening
import de.emilyshub.languages.Missed
import de.emilyshub.languages.ExampleSentence
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.PracticeRound
import de.emilyshub.languages.Prompt
import de.emilyshub.languages.Rating
import de.emilyshub.languages.RoundBalance
import de.emilyshub.languages.TypedAnswer
import de.emilyshub.languages.Workload
import de.emilyshub.learningcore.LearningRandom
import de.emilyshub.learningcore.SequenceEvaluation
import de.emilyshub.learningcore.SequenceEvaluator
import de.emilyshub.speech.Speech
import de.emilyshub.ui.ChoiceChip
import de.emilyshub.ui.DirectedBy
import de.emilyshub.ui.learning.SequenceOrderBoard
import de.emilyshub.ui.launchNow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Practising the cards of the language [languageId] (SPEC.md §15): its workload of today, one card at a time, "7 von 23"
 * above it, its front large; "Aufdecken" shows the back, the transcription and the note, then the four answers, each
 * with the interval it would give. Each answer is kept at once; "Nochmal" brings the card again at the end of the round.
 * Left any time, "Üben" goes on where it was. At the end, "Für heute geschafft". Archived or gone meanwhile, it closes.
 * The last answer can be taken back while it is open, the card then shown again covered, the round as it was (#145).
 * With a [selection], it asks all the cards of a topic (#107) or of an exam's topics (#148) instead, each once, those
 * due first, and ends with "Thema geübt" or "Prüfung geübt".
 * The card shown is opened in its editor by [onEditCard] (#146): back, the practice is where it was, the card covered
 * or not as it was, with its texts changed; deleted, or no more asked the way it was shown, the round goes on with the
 * next, as the workload no longer has it.
 * At the end, how it came out: each way asked today by its first answer of the day, from the log ("19 gewusst ·
 * 4 Nochmal"); after the day's workload, the other language with the most still open is offered, "Weiter mit
 * Italienisch (12)", which [onPractiseNext] practises in its place (#147).
 * With a voice of the phone chosen for the language, a loudspeaker reads its side aloud when pressed (#157).
 * Chosen for the language, the Hör-Abfrage reads its front aloud instead of showing it ([CardFace], #175); with its voice
 * gone meanwhile, the practice reads again, as chosen from then on, and says so above the card it was found at.
 * Chosen for the language, the answer is typed rather than uncovered (#153), the same in a topic or exam practised.
 * With [CardSelection.Missed], it asks the ways not known today, those whose last answer today was "Nochmal", until each
 * is known, and ends with "Nicht gewusste geübt" (#166); after the day's workload, with any of them still not known,
 * "Nicht gewusste üben (4)" practises them in its place ([onPractiseMissed]).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun PracticeScreen(
    flashcards: Flashcards,
    speech: Speech,
    day: Day,
    languageId: Long,
    onBack: () -> Unit,
    onEditCard: (cardId: Long) -> Unit,
    onPractiseNext: (languageId: Long) -> Unit,
    selection: CardSelection? = null,
    onPractiseMissed: () -> Unit = {},
    random: LearningRandom = LearningRandom.System,
) {
    val state by remember(flashcards, day, languageId, selection) {
        day.dates().flatMapLatest { today ->
            if (selection == null) {
                flashcards.workloads.of(languageId, today).map { it?.let(::Practising) }
            } else if (selection == CardSelection.Missed) {
                // None not known any more is a round done, not a language gone.
                flashcards.missed(today).map { PractisingMissed(it[languageId] ?: Missed(emptyList(), emptySet())) }
            } else {
                flashcards.practice(selection, today).map { it?.let(::PractisingSelection) }
            }
        }.map<PracticeState?, PracticeState> { it ?: Gone }
    }.collectAsState(initial = Reading)
    // The Runde: kept through a turn and the lock, but for a card on its way.
    var practice by rememberSaveable { mutableStateOf(PracticeRound(selection)) }
    val scope = rememberCoroutineScope()

    val shown = state
    if (shown == Gone) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val name by remember(flashcards, languageId) { flashcards.languageName(languageId) }.collectAsState(initial = "")
    val voice by remember(flashcards, languageId) { flashcards.voice(languageId) }.collectAsState(initial = null)
    val readAloud = rememberReadAloud(speech, voice)
    DisposableEffect(flashcards) { onDispose { flashcards.stopAudio() } }
    // Read before the first card shows, so that it does not show "Aufdecken" first where the answer is to be typed.
    val asked by remember(flashcards, languageId) { flashcards.answering(languageId) }.collectAsState(initial = null)
    val hasAnyAudio by remember(flashcards, languageId) { flashcards.observeHasAnyAudio(languageId) }.collectAsState(initial = null)
    // The phone's voices, asked only while listening is chosen (#175).
    val voices = if (asked?.listening == true && (asked?.voice != null || hasAnyAudio == false)) rememberOfflineVoices(speech) else null
    // Listening chosen, the first card waits for the voices (and audio check), so as not to show what is to be heard (#175).
    val asking = asked?.let {
        if (it.listening && hasAnyAudio == null) null else Listening.asking(it.listening, it.voice, voices, hasAudio = hasAnyAudio == true)
    }
    val listen = rememberListen(speech, asked?.voice, asked?.slowerPercent ?: Listening.SLOWER_DEFAULT)
    // Its voice gone, the practice reads again, as chosen from then on, and says so once: above the card it was found
    // at, the step of the round kept for that.
    var voiceGoneAt by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(asking) {
        if (asking == Asking.VoiceGone) {
            voiceGoneAt = practice.step
            flashcards.setListening(languageId, listening = false)
        }
    }
    val workload = practice.cards(
        workload = (shown as? Practising)?.workload,
        selected = (shown as? PractisingSelection)?.cards,
        today = day.today(),
        missed = (shown as? PractisingMissed)?.missed,
    )
    // A card taken back is the round's again once the cards have it again, or no more once it is gone.
    val settled = workload?.let(practice::settledBy)
    if (settled != null && settled != practice) SideEffect { practice = settled }
    val card = workload?.let(practice::shown)
    val idle = practice.idle
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    IconButton(onClick = { card?.let { onEditCard(it.id) } }, enabled = card != null && idle) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.card_edit))
                    }
                    IconButton(
                        onClick = {
                            if (!practice.canTakeBack) return@IconButton
                            practice = practice.takingBack()
                            scope.launchNow { practice = practice.takenBack(flashcards) }
                        },
                        enabled = practice.canTakeBack,
                    ) {
                        Icon(UndoIcon, contentDescription = stringResource(R.string.practice_take_back))
                    }
                },
            )
        },
    ) { contentPadding ->
        val howAsked = asked
        if (workload == null || howAsked == null || asking == null) return@Scaffold
        if (card == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.padding(top = 48.dp))
                val done = when (selection) {
                    null -> R.plurals.practice_done
                    is CardSelection.OfTopic -> R.plurals.practice_topic_done
                    is CardSelection.OfExam -> R.plurals.practice_exam_done
                    CardSelection.Missed -> R.plurals.practice_missed_done
                }
                Text(
                    pluralStringResource(done, workload.doneToday.size, workload.doneToday.size),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                val asked = workload.doneToday.map { it.key }
                val today = day.today()
                val balance by produceState<RoundBalance?>(null, flashcards, asked, today) { value = flashcards.balance(asked, today) }
                // Of the ways not known today, each first answer today was "Nochmal": no balance to tell.
                balance?.takeIf { it.known + it.again > 0 && selection != CardSelection.Missed }?.let {
                    Text(
                        stringResource(R.string.practice_balance, it.known, it.again),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                // Only after the day's workload: a topic or exam practised is done when it is.
                val next by remember(flashcards, day, languageId, selection) {
                    if (selection != null) flowOf(null) else day.dates().flatMapLatest { flashcards.workloads.next(languageId, it) }
                }.collectAsState(initial = null)
                val other = next
                // After the day's workload, those left not known today, to practise before the next language.
                val missed by remember(flashcards, day, languageId, selection) {
                    if (selection != null) flowOf(0) else day.dates().flatMapLatest { flashcards.missed(it) }.map { it[languageId]?.open?.size ?: 0 }
                }.collectAsState(initial = 0)
                if (missed > 0) {
                    Button(onClick = onPractiseMissed) { Text(stringResource(R.string.practice_missed, missed)) }
                }
                if (other != null) {
                    val label: @Composable () -> Unit = { Text(stringResource(R.string.practice_next, other.name, other.open)) }
                    // Below those not known, the next language is the lesser way.
                    if (missed > 0) OutlinedButton(onClick = { onPractiseNext(other.id) }, content = { label() }) else Button(onClick = { onPractiseNext(other.id) }, content = { label() })
                }
                // Below the next language, back is the lesser way.
                val back: @Composable () -> Unit = { Text(stringResource(R.string.practice_back)) }
                if (other != null || missed > 0) OutlinedButton(onClick = onBack, content = { back() }) else Button(onClick = onBack, content = { back() })
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val (position, total) = practice.position(workload)
            // How far the round has come: the cards answered before the one shown.
            LinearProgressIndicator(progress = { (position - 1).toFloat() / total }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.practice_position, position, total),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (voiceGoneAt == practice.step) {
                Text(
                    stringResource(R.string.practice_voice_gone),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            // Also by the card: back from its editor (#146) with another one shown, that one starts covered, as the state
            // kept then is that of the card left, which would be restored whatever the card.
            key(practice.step, card.key) {
                DisposableEffect(card.key) { onDispose { flashcards.stopAudio() } }
                val family by remember(flashcards, languageId, card.card.root, card.id) { flashcards.family(languageId, card.card.root, except = card.id) }
                    .collectAsState(initial = emptyList())
                val rootsShown by remember(flashcards, languageId) { flashcards.rootsShown(languageId) }.collectAsState(initial = false)
                val hasCardAudio by remember(flashcards, card.id) { flashcards.observeHasAudio(card.id) }.collectAsState(initial = null)
                if (hasCardAudio != null) {
                    val slowerRate = Listening.rate(howAsked.slowerPercent)
                    val playCardAudio: (slower: Boolean) -> Unit = remember(flashcards, speech, card.id, slowerRate, scope) {
                        { slower ->
                            speech.stop()
                            scope.launchNow { flashcards.playAudio(card.id, if (slower) slowerRate else 1f) }
                        }
                    }
                    val cardReadAloud: ((String) -> Unit)? = when {
                        hasCardAudio == true -> { _ -> playCardAudio(false) }
                        readAloud != null -> { text ->
                            flashcards.stopAudio()
                            readAloud(text)
                        }
                        else -> null
                    }
                    val cardListen: ((String, Boolean) -> Unit)? = when {
                        !asking.listens -> null
                        hasCardAudio == true -> { _, slower -> playCardAudio(slower) }
                        readAloud != null -> { text, slower ->
                            flashcards.stopAudio()
                            listen(text, slower)
                        }
                        else -> null
                    }
                    val autoPlayAudio: (() -> Unit)? = if (hasCardAudio == true && cardListen == null) {
                        { playCardAudio(false) }
                    } else {
                        null
                    }
                    CardFace(
                        prompt = card,
                        root = card.card.root.takeIf { rootsShown }.orEmpty(),
                        family = family.map { it.front },
                        intervals = flashcards.intervals(card),
                        hint = workload.firstTime,
                        enabled = idle,
                        readAloud = cardReadAloud,
                        listen = cardListen,
                        autoPlayAudio = autoPlayAudio,
                        answering = howAsked,
                        random = random,
                        onAnswer = { rating ->
                            practice = practice.answering(card)
                            scope.launchNow { practice = practice.answered(flashcards, card, rating) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Material's "Undo", mirrored right to left. */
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

/**
 * The card shown, the way [prompt] asks it: what is asked large, its back, or reversed its front, with "Rückrichtung"
 * above it (#141); once revealed, the other side, the transcription and the note. Below, always at the same place for
 * the thumb, "Aufdecken", which a tap on the card does too, then the four answers, each with its interval of
 * [intervals] under it, as TalkBack also says it, and the [hint] under them on the first practice. With [readAloud], a
 * loudspeaker reads its front, the side in the language, when pressed: asked from it, under it; reversed, only once
 * uncovered, so as not to give the answer away (#157). With [autoPlayAudio], an imported audio file of the card plays
 * automatically once when the front is shown (and once when uncovered in reverse). Its Beispielsatz (#155), once uncovered, stands under the other
 * side with its front marked there; asked from its back, it stands under the question already, with a gap where its
 * front is ([ExampleSentence]), until the card is uncovered. One that does not have its front so shows only uncovered.
 * [answering] typed (#153), a field under the question takes the answer, with the keyboard open, asked for the language
 * when the side in it is to be typed; "Prüfen" or Enter uncovers the card and compares ([TypedAnswer]), "Weiß nicht"
 * uncovers it as an answer wrong. Right, "Richtig" and "Gut" set apart; right but for the vowel marks, so said, with both
 * spellings; wrong, what was typed struck through above the answer, and "Nochmal" set apart. Only a suggestion: all four
 * answers stay. What was typed is not kept. Its side in the language is asked without its vowel marks where
 * [answering] says so (#154), always or once this way is sure (#174), and shown with them once uncovered; asked from
 * its back, nothing changes. Uncovered, its
 * Wurzel ([root]) under the note and the fronts of its Wortfamilie ([family]): "Gleiche Wurzel: كتاب · مكتب" (#172);
 * nothing for none, or while its language shows no roots.
 * With [listen], the Hör-Abfrage (#175): asked from its front, the front is read aloud as the card appears and not
 * shown, "Nochmal hören" and "Langsamer" in its place, until uncovered, when all is shown as otherwise, the vowel
 * marks as they are; asked from its back, as otherwise, the front read aloud once uncovered. Typed, the meaning is
 * typed as ever.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardFace(
    prompt: Prompt,
    intervals: Map<Rating, Int>,
    hint: Boolean,
    enabled: Boolean,
    onAnswer: (Rating) -> Unit,
    modifier: Modifier = Modifier,
    readAloud: ((String) -> Unit)? = null,
    listen: ((text: String, slower: Boolean) -> Unit)? = null,
    autoPlayAudio: (() -> Unit)? = null,
    answering: Answering = Answering(),
    root: String = "",
    family: List<String> = emptyList(),
    random: LearningRandom = LearningRandom.System,
) {
    val card = prompt.card
    val sequenceCard = prompt.sequenceCard
    val isOrder = prompt.isOrder && sequenceCard != null
    // Each card starts covered, each way.
    var revealed by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf(false) }
    // Heard: its front played as it appeared, or reversed once uncovered; only once, not again on a turn.
    var heard by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf(false) }
    val hearing = listen != null && !prompt.reverse && !prompt.isCloze && !isOrder && !revealed
    LaunchedEffect(listen != null, autoPlayAudio != null, revealed) {
        if (!heard && (!prompt.reverse || revealed)) {
            when {
                listen != null && !prompt.isCloze && !isOrder -> {
                    heard = true
                    listen(card.displayFront, false)
                }
                autoPlayAudio != null && !isOrder -> {
                    heard = true
                    autoPlayAudio()
                }
            }
        }
    }
    // Typed, what was typed and how it compared once checked; none while not, or "Weiß nicht" pressed.
    var typed by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf("") }
    var verdict by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf<TypedAnswer?>(null) }
    val shuffledOrder = remember(card.id, prompt.promptKey, prompt.lastReview, sequenceCard) {
        sequenceCard?.shuffled(random).orEmpty()
    }
    var orderSelectedIds by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf(emptyList<Int>()) }
    var orderEvaluation by rememberSaveable(card.id, prompt.promptKey, prompt.lastReview) { mutableStateOf<SequenceEvaluation?>(null) }
    val hearingTarget = listen != null && !prompt.reverse && !prompt.isCloze && !isOrder && answering.listeningTarget
    val typing = !isOrder && (answering.typed || prompt.isCloze || hearingTarget)
    val chips = remember(card.answerChips, prompt.isCloze) {
        if (prompt.isCloze) AnswerChips.parse(card.answerChips) else emptyList()
    }
    val check = {
        verdict = when {
            prompt.isCloze -> TypedAnswer.checkAll(typed, prompt.clozeAnswers, strictMarks = card.strictMarks)
            hearingTarget -> TypedAnswer.check(typed, card.displayFront, strictMarks = answering.listeningStrictMarks)
            else -> TypedAnswer.check(typed, prompt.answer)
        }
        revealed = true
    }
    val unknown = {
        verdict = TypedAnswer.Wrong
        typed = ""
        revealed = true
    }
    val example = card.example.ifEmpty { null }
    val word = remember(card.example, card.front) { example?.let { ExampleSentence.wordIn(it, card.front) } }
    // Asked from the back, the sentence with its gap is a help to the question.
    val exampleAsHelp = prompt.reverse && word != null
    Column(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                // Anywhere on the card uncovers it; TalkBack has the button for it. Not while typing or ordering.
                .pointerInput(revealed, typing, isOrder) { if (!revealed && !typing && !isOrder) detectTapGestures { revealed = true } }
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isOrder) {
                Text(stringResource(R.string.practice_order_mark), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            } else if (prompt.reverse) {
                Text(stringResource(R.string.practice_reverse), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            } else if (prompt.isCloze) {
                Text(stringResource(R.string.card_cloze_mark), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (sequenceCard != null) {
                if (card.back.isNotBlank()) {
                    Text(card.back, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                SequenceOrderBoard(
                    shuffledItems = shuffledOrder,
                    selectedIds = orderSelectedIds,
                    evaluation = orderEvaluation,
                    expectedSteps = sequenceCard.steps,
                    onTapAvailable = { item ->
                        if (item.id !in orderSelectedIds) orderSelectedIds = orderSelectedIds + item.id
                    },
                    onTapSelected = { id ->
                        orderSelectedIds = orderSelectedIds.filterNot { it == id }
                    },
                    onMoveSelected = { from, to ->
                        if (from in orderSelectedIds.indices && to in orderSelectedIds.indices) {
                            orderSelectedIds = orderSelectedIds.toMutableList().also {
                                val moved = it.removeAt(from)
                                it.add(to, moved)
                            }
                        }
                    },
                    onReset = { orderSelectedIds = emptyList() },
                    compactChips = true,
                )
            } else if (hearing) {
                // Heard, not shown, until uncovered (#175).
                ListenButtons(onAgain = { listen.invoke(card.displayFront, false) }, onSlower = { listen.invoke(card.displayFront, true) })
            } else {
                // Its side asked without its vowel marks, if so chosen, and with them once uncovered (#154, #174); the back
                // as it is. Listened to, the marks play no part: it is shown only uncovered (#175).
                val question = when {
                    prompt.isCloze && revealed -> card.displayFront
                    prompt.isCloze -> prompt.question
                    listen != null -> prompt.question
                    else -> answering.vowelMarksHidden.question(prompt, uncovered = revealed)
                }
                Text(question, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (!prompt.reverse) readAloud?.let { ReadAloudButton(it, card.displayFront) }
            }
            if (!isOrder && example != null && exampleAsHelp) ExampleLine(example, word, covered = !revealed)
            if (typing && !revealed) {
                // Asked from its back, as a grammar cloze, or in target-language listening, the target language is typed (#141, #203).
                AnswerField(
                    typed,
                    onChange = { typed = it },
                    locale = answering.locale.takeIf { prompt.reverse || prompt.isCloze || hearingTarget },
                    onDone = check,
                )
                if (chips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        chips.forEach { chip ->
                            ChoiceChip(chip, chosen = typed == chip) {
                                typed = AnswerChips.applyTap(typed, chip, chips)
                            }
                        }
                    }
                }
            }
            if (revealed) {
                HorizontalDivider()
                verdict?.let { TypedVerdict(it, typed) }
                Text(prompt.answer, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (prompt.isCloze && card.back.isNotEmpty()) {
                    Text(card.back, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (prompt.reverse || isOrder) readAloud?.let { ReadAloudButton(it, if (isOrder) card.example else card.displayFront) }
                if (!isOrder && example != null && !exampleAsHelp) ExampleLine(example, word, covered = false)
                if (card.transcription.isNotEmpty()) {
                    Text(card.transcription, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                if (card.note.isNotEmpty()) {
                    Text(card.note, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (InputText.isVisible(root)) {
                    Text(stringResource(R.string.practice_root, root), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (family.isNotEmpty()) {
                    Text(
                        stringResource(R.string.card_root_family, family.joinToString(" · ")),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Over the keyboard, open while an answer is typed.
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!revealed && sequenceCard != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            orderEvaluation = SequenceEvaluator.evaluate(sequenceCard.steps, emptyList<String>())
                            revealed = true
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.practice_unknown)) }
                    Button(
                        onClick = {
                            val byId = shuffledOrder.associateBy { it.id }
                            val selectedItems = orderSelectedIds.mapNotNull { byId[it] }
                            orderEvaluation = SequenceEvaluator.evaluate(sequenceCard.steps, selectedItems)
                            revealed = true
                        },
                        enabled = orderSelectedIds.size == sequenceCard.steps.size,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.practice_check)) }
                }
            } else if (!revealed && typing) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = unknown, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.practice_unknown)) }
                    Button(onClick = check, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.practice_check)) }
                }
            } else if (!revealed) {
                Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.practice_reveal)) }
            } else {
                val suggested = orderEvaluation?.suggestedRating ?: when (verdict) {
                    TypedAnswer.Right, TypedAnswer.RightButMarks -> Rating.Good
                    TypedAnswer.WrongMarks, TypedAnswer.Wrong -> Rating.Again
                    null -> null
                }
                Answers(intervals, enabled, onAnswer, suggested)
                if (hint) {
                    Text(stringResource(R.string.practice_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * In the place of the question of the Hör-Abfrage (#175): "Nochmal hören" reads the front again ([onAgain]),
 * "Langsamer" at the language's slower rate ([onSlower]).
 */
@Composable
private fun ListenButtons(onAgain: () -> Unit, onSlower: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        OutlinedButton(onClick = onAgain) { Text(stringResource(R.string.practice_listen_again)) }
        OutlinedButton(onClick = onSlower) { Text(stringResource(R.string.practice_listen_slower)) }
    }
}

/**
 * The field the answer is typed in (#153), with the keyboard open as it shows, asked for [locale] where it is known; Enter
 * checks it ([onDone]). Laid out right to left while what is typed starts so.
 */
@Composable
private fun AnswerField(text: String, onChange: (String) -> Unit, locale: Locale?, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    DirectedBy(text) {
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.practice_answer)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
                hintLocales = locale?.let { LocaleList(ComposeLocale(it.toLanguageTag())) },
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
        )
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/**
 * How the answer [typed] compared ([verdict]): "Richtig"; right but for the vowel marks, so said, with what was typed;
 * wrong marks in strict mode, clearly marked as error with what was typed; wrong, what was typed struck through, if anything was.
 */
@Composable
private fun TypedVerdict(verdict: TypedAnswer, typed: String) {
    val center = Modifier.fillMaxWidth()
    when (verdict) {
        TypedAnswer.Right ->
            Text(stringResource(R.string.practice_typed_right), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = center)
        TypedAnswer.RightButMarks -> {
            Text(stringResource(R.string.practice_typed_marks), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = center)
            Text(stringResource(R.string.practice_typed_was, InputText.singleLine(typed)), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = center)
        }
        TypedAnswer.WrongMarks -> {
            val wrongMarks = stringResource(R.string.practice_typed_wrong_marks)
            Text(wrongMarks, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = center)
            if (InputText.isVisible(typed)) {
                Text(
                    InputText.singleLine(typed),
                    style = MaterialTheme.typography.titleMedium.copy(textDecoration = TextDecoration.LineThrough),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = center.semantics { stateDescription = wrongMarks },
                )
            }
        }
        TypedAnswer.Wrong -> if (InputText.isVisible(typed)) {
            // Struck through is not heard: TalkBack says it is wrong.
            val wrong = stringResource(R.string.practice_typed_wrong)
            Text(
                InputText.singleLine(typed),
                style = MaterialTheme.typography.titleMedium.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = center.semantics { stateDescription = wrong },
            )
        }
    }
}

/**
 * A card's Beispielsatz [sentence] (#155): [covered], with [ExampleSentence.GAP] in place of its front at [word]; else
 * with its front there marked, in bold and the primary colour. Without [word], the sentence as it is.
 */
@Composable
private fun ExampleLine(sentence: String, word: IntRange?, covered: Boolean) {
    val marked = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    val text = buildAnnotatedString {
        if (word == null) {
            append(sentence)
        } else {
            append(sentence.substring(0, word.first))
            withStyle(marked) { append(if (covered) ExampleSentence.GAP else sentence.substring(word)) }
            append(sentence.substring(word.last + 1))
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

/**
 * The four answers in a row, each with its interval of [intervals] under it, "Nochmal" set apart in its colour; the one
 * [suggested] by an answer typed (#153) filled, and so said.
 */
@Composable
private fun Answers(intervals: Map<Rating, Int>, enabled: Boolean, onAnswer: (Rating) -> Unit, suggested: Rating? = null) {
    val suggestion = stringResource(R.string.practice_suggested)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ANSWERS.forEach { (rating, label) ->
            val interval = ReadableInterval.of(intervals.getValue(rating))
            val spoken = interval.spoken().let { if (rating == suggested) "$it, $suggestion" else it }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                // Four in a row leave little room on a narrow phone: less padding, and the label shrinks rather than being cut off.
                FilledTonalButton(
                    onClick = { onAnswer(rating) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    colors = when {
                        rating == suggested && rating == Rating.Again -> ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                        rating == suggested -> ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        rating == Rating.Again -> ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        else -> ButtonDefaults.filledTonalButtonColors()
                    },
                    // The interval is said with the answer, not on its own after it.
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { stateDescription = spoken },
                ) {
                    Text(stringResource(label), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize))
                }
                Text(interval.shown(), style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

/**
 * An interval of [days] as an answer's button tells it: in days below a month ("8 T"), then in months ("4,5 Mon."),
 * from a year on in years ("2,1 J."), to one decimal below ten, whole from ten on. Months are of 30.44 days, years of
 * 365.25, as on average.
 */
internal data class ReadableInterval(val unit: IntervalUnit, val tenths: Int) {
    /** The number, with a decimal comma below ten unless it is whole. */
    val number: String
        get() = when {
            tenths >= 100 || tenths % 10 == 0 -> ((tenths + 5) / 10).toString()
            else -> "${tenths / 10},${tenths % 10}"
        }

    /** Whether it is exactly one, which German says in the singular. */
    private val one: Boolean get() = tenths == 10

    /** As it stands under the button. */
    @Composable
    fun shown(): String = when (unit) {
        IntervalUnit.Days -> stringResource(R.string.practice_days, tenths / 10)
        IntervalUnit.Months -> stringResource(R.string.practice_months, number)
        IntervalUnit.Years -> stringResource(R.string.practice_years, number)
    }

    /** As TalkBack says it, written out: "in 8 Tagen". */
    @Composable
    fun spoken(): String = when (unit) {
        IntervalUnit.Days -> pluralStringResource(R.plurals.practice_in_days, tenths / 10, tenths / 10)
        IntervalUnit.Months -> pluralStringResource(R.plurals.practice_in_months, if (one) 1 else 2, number)
        IntervalUnit.Years -> pluralStringResource(R.plurals.practice_in_years, if (one) 1 else 2, number)
    }

    companion object {
        /** From how many days an interval is told in months. */
        const val MONTH_FROM = 31

        /** From how many days an interval is told in years. */
        const val YEAR_FROM = 365

        fun of(days: Int): ReadableInterval = when {
            days < MONTH_FROM -> ReadableInterval(IntervalUnit.Days, days * 10)
            days < YEAR_FROM -> ReadableInterval(IntervalUnit.Months, (days * 10 / 30.44).roundToInt())
            else -> ReadableInterval(IntervalUnit.Years, (days * 10 / 365.25).roundToInt())
        }
    }
}

/** What an interval is told in. */
internal enum class IntervalUnit { Days, Months, Years }

/** The four answers, in their order, with their labels. */
private val ANSWERS = listOf(
    Rating.Again to R.string.practice_again,
    Rating.Hard to R.string.practice_hard,
    Rating.Good to R.string.practice_good,
    Rating.Easy to R.string.practice_easy,
)

/** The practice as it is read: not yet, the workload of the day, or nothing once the language is archived or gone. */
private sealed interface PracticeState

private data object Reading : PracticeState

private data object Gone : PracticeState

private data class Practising(val workload: Workload) : PracticeState

/** A topic or exam practised (#107, #148): all its [cards], the ways they are asked, in their order. */
private data class PractisingSelection(val cards: List<Prompt>) : PracticeState

/** The ways not known today practised (#166): [missed], those answered "Nochmal" today and which of them are so still. */
private data class PractisingMissed(val missed: Missed) : PracticeState
