package de.emilyshub.ui.languages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.inbox.Inbox
import de.emilyshub.languages.AnswerChips
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.CardKind
import de.emilyshub.languages.CardProblem
import de.emilyshub.languages.ExampleSentence
import de.emilyshub.languages.Flashcards
import de.emilyshub.learning.ClozeText
import de.emilyshub.learningcore.SequenceCard
import de.emilyshub.speech.Speech
import de.emilyshub.ui.ChoiceChip
import de.emilyshub.ui.DirectedBy
import de.emilyshub.ui.differsAsSaved
import de.emilyshub.ui.fields.LengthHint
import de.emilyshub.ui.fields.Problem
import de.emilyshub.ui.fields.SaveBar
import de.emilyshub.ui.fields.rememberFirstField
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.rememberClosing
import de.emilyshub.ui.rememberLeaving
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.Serializable

/**
 * What the editor of cards opens: a new one of the language [New.languageId], or one saved already, or a new one made
 * of the inbox's entry [FromInbox.entryId], which starts as [FromInbox.draft] and leaves the inbox once saved (#152).
 */
sealed interface CardEditorTarget : Serializable {
    data class New(val languageId: Long) : CardEditorTarget

    data class FromInbox(val languageId: Long, val entryId: Long, val draft: CardDraft) : CardEditorTarget

    data class Edit(val cardId: Long) : CardEditorTarget
}

/**
 * A card of the Vokabeltrainer (SPEC.md §15), new or saved: its front and back, needed, its transcription and note, and
 * one of its language's topics if wished. A front another card of the language has already is refused ("Diese Karte
 * gibt es schon"), told already while it is typed. Each field is laid out right to left while what is typed starts so,
 * as in the notes. A new one can be saved with "Speichern und neue", which leaves the editor open for the next card,
 * with the topic and both ways as they were, so that a list is typed in one go. A saved one is deleted here, after
 * asking, with all it learnt. One that hakt says so atop, with what helps (#149). With a voice chosen for its language,
 * a loudspeaker at the front reads it aloud to listen to (#157). Its Beispielsatz (#155) tells when the front does not
 * stand in it as the practice looks for it, which then shows it only once the card is uncovered. While its language shows
 * roots (#172), its Wurzel is typed under the note, and its Wortfamilie, as typed, stands under it, each card of it opened
 * by [onOpenCard].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardEditorScreen(
    flashcards: Flashcards,
    speech: Speech,
    inbox: Inbox,
    target: CardEditorTarget,
    onClose: () -> Unit,
    onOpenCard: (Long) -> Unit = {},
) {
    val cardId = (target as? CardEditorTarget.Edit)?.cardId
    val fromInbox = target as? CardEditorTarget.FromInbox
    var languageId by rememberSaveable {
        mutableStateOf(
            when (target) {
                is CardEditorTarget.New -> target.languageId
                is CardEditorTarget.FromInbox -> target.languageId
                is CardEditorTarget.Edit -> null
            },
        )
    }
    var original by rememberSaveable { mutableStateOf<CardDraft?>(null) }
    var draft by rememberSaveable { mutableStateOf(fromInbox?.draft ?: CardDraft()) }
    // The form as a new one starts out, to tell whether anything was typed; after "Speichern und neue", the next one.
    var fresh by rememberSaveable { mutableStateOf(draft) }
    var showProblems by rememberSaveable { mutableStateOf(false) }
    // Found only on saving: a front taken, a topic gone.
    var refused by rememberSaveable { mutableStateOf(emptySet<CardProblem>()) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // Whether the card was asked from its back already: ticking that off then forgets what was planned so, once asked (#141).
    var reverseAsked by rememberSaveable { mutableStateOf(false) }
    var untickingReverse by rememberSaveable { mutableStateOf(false) }
    // Whether it hakt (#149), told atop.
    var stuck by rememberSaveable { mutableStateOf(false) }
    // While a card is saved by "Speichern und neue", not twice.
    var savingNext by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scroll = rememberScrollState()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    val language = languageId
    if (language == null || (cardId != null && original == null)) {
        LaunchedEffect(cardId) {
            val savedWithPrompts = flashcards.cardWithPrompts(checkNotNull(cardId))
            if (savedWithPrompts == null) {
                onClose()
            } else {
                val saved = savedWithPrompts.card
                draft = CardDraft.of(savedWithPrompts)
                original = draft
                reverseAsked = savedWithPrompts.reverseAsked
                stuck = flashcards.stuck(saved.id)
                languageId = saved.languageId
            }
        }
        return
    }
    val voice by remember(flashcards, language) { flashcards.voice(language) }.collectAsState(initial = null)
    val readAloud = rememberReadAloud(speech, voice)
    DisposableEffect(flashcards) { onDispose { flashcards.stopAudio() } }
    val hasCardAudio by remember(flashcards, cardId) {
        if (cardId != null) flashcards.observeHasAudio(cardId) else flowOf(false)
    }.collectAsState(initial = false)
    val cardReadAloud: ((String) -> Unit)? = when {
        cardId != null && hasCardAudio -> { _ ->
            speech.stop()
            scope.launchNow { flashcards.playAudio(cardId) }
        }
        readAloud != null -> { text ->
            flashcards.stopAudio()
            readAloud(text)
        }
        else -> null
    }
    val topics by remember(flashcards, language) { flashcards.tab(language).map { it?.topics.orEmpty() } }.collectAsState(initial = emptyList())
    val rootsShown by remember(flashcards, language) { flashcards.rootsShown(language) }.collectAsState(initial = false)
    val typedRoot = InputText.singleLine(draft.root)
    val family by remember(flashcards, language, typedRoot, cardId) { flashcards.family(language, typedRoot, except = cardId) }
        .collectAsState(initial = emptyList())
    val problems = draft.problems + refused
    val closeWith = rememberClosing(onClose)
    val firstField = rememberFirstField(new = cardId == null)
    // Told while the front is typed, a moment after the last key, and not only on saving.
    val takenWhileTyping by produceState(false, language, draft.front) {
        delay(TAKEN_CHECK_DELAY_MS)
        value = flashcards.frontTaken(language, draft.front, except = cardId)
    }
    val showFailure = {
        showProblems = true
        firstField.saveFailed(
            atField = draft.problems.any {
                it == CardProblem.FrontMissing || it == CardProblem.FrontTooLong || it == CardProblem.ClozeBlanksMissing
            },
        )
    }
    val save = {
        if (draft.problems.isNotEmpty()) {
            showFailure()
        } else {
            val saved = draft
            closeWith.leaveThrough {
                val saving = if (cardId == null) flashcards.create(language, saved) else flashcards.save(cardId, saved)
                when (saving) {
                    is Saving.Saved -> {
                        if (fromInbox != null) inbox.sortedOut(fromInbox.entryId)
                        onClose()
                    }
                    is Saving.Refused -> {
                        refused = saving.problems
                        showProblems = true
                        if (CardProblem.TopicNotOffered in saving.problems) draft = draft.copy(topicId = null)
                        closeWith.reopen()
                    }
                }
            }
        }
    }
    val saveNext: () -> Unit = {
        if (draft.problems.isNotEmpty()) {
            showFailure()
        } else if (!savingNext) {
            val saved = draft
            savingNext = true
            scope.launchNow {
                when (val saving = flashcards.create(language, saved)) {
                    is Saving.Saved -> {
                        // The next card of the same list: its kind, topic, ways and grammar options as they were.
                        val next = CardDraft(
                            topicId = saved.topicId,
                            bothWays = saved.bothWays,
                            kind = saved.kind,
                            strictMarks = saved.strictMarks,
                            answerChips = saved.answerChips,
                        )
                        draft = next
                        fresh = next
                        showProblems = false
                        refused = emptySet()
                        scroll.scrollTo(0)
                        firstField.focus()
                        snackbar.currentSnackbarData?.dismiss()
                        val cleaned = saved.cleaned()
                        val shownFront = if (cleaned.kind == CardKind.Cloze) ClozeText.parse(cleaned.front).plainText else cleaned.front
                        launch { snackbar.showSnackbar(resources.getString(R.string.card_made, shownFront)) }
                    }
                    is Saving.Refused -> {
                        refused = saving.problems
                        showProblems = true
                        if (CardProblem.TopicNotOffered in saving.problems) draft = draft.copy(topicId = null)
                    }
                }
                savingNext = false
            }
        }
    }
    val leave = rememberLeaving(
        closing = closeWith,
        changed = { differsAsSaved(draft, original ?: fresh, CardDraft::cleaned) },
        onSave = save,
        onDiscard = onClose,
    )
    val change = { changed: CardDraft ->
        draft = changed
        refused = emptySet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (cardId == null) R.string.card_new else R.string.card_edit), modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (cardId != null) {
                        IconButton(onClick = { deleting = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.card_delete))
                        }
                    }
                },
            )
        },
        // "Speichern und neue" not for an entry of the inbox, which leaves it with the one card.
        bottomBar = { if (cardId == null && fromInbox == null) NewCardSaveBar(onSaveNext = saveNext, onSave = save, enabled = !savingNext) else SaveBar(onSave = save) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (stuck) {
                Text(
                    stringResource(R.string.card_stuck_hint),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val isCloze = draft.kind == CardKind.Cloze
            if (cardId == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.card_kind_vocab), chosen = !isCloze) {
                        if (isCloze) change(draft.copy(kind = CardKind.Vocab))
                    }
                    ChoiceChip(stringResource(R.string.card_kind_cloze), chosen = isCloze) {
                        if (!isCloze) change(draft.copy(kind = CardKind.Cloze, strictMarks = true))
                    }
                }
            }
            val clean = draft.cleaned()
            val parsedCloze = remember(draft.front, isCloze) { if (isCloze) ClozeText.parse(draft.front) else null }
            val spokenFront = if (isCloze) ClozeText.parse(clean.front).plainText else clean.front
            val frontProblem = when {
                showProblems && CardProblem.FrontMissing in problems -> stringResource(R.string.card_front_missing)
                showProblems && CardProblem.ClozeBlanksMissing in problems -> stringResource(R.string.card_cloze_blanks_missing)
                CardProblem.FrontTaken in problems || takenWhileTyping -> stringResource(R.string.card_front_taken)
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DirectedBy(draft.front) {
                    OutlinedTextField(
                        value = draft.front,
                        onValueChange = { change(draft.copy(front = it)) },
                        label = { Text(stringResource(if (isCloze) R.string.card_cloze_front else R.string.card_front)) },
                        singleLine = !isCloze,
                        minLines = if (isCloze) 3 else 1,
                        keyboardOptions = if (isCloze) KeyboardOptions.Default else KeyboardOptions(imeAction = ImeAction.Next),
                        isError = frontProblem != null || CardProblem.FrontTooLong in problems,
                        supportingText = {
                            when {
                                frontProblem != null -> Text(frontProblem)
                                CardProblem.FrontTooLong in problems -> LengthHint(InputText.lengthOf(clean.front), Card.frontMax(draft.kind))
                                parsedCloze != null && parsedCloze.groups.size == 1 -> Text(stringResource(R.string.card_cloze_one_blank))
                                parsedCloze != null && parsedCloze.groups.size > 1 -> Text(stringResource(R.string.card_cloze_blanks_count, parsedCloze.groups.size))
                                else -> LengthHint(InputText.lengthOf(clean.front), Card.frontMax(draft.kind))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(firstField.requester),
                        trailingIcon = cardReadAloud?.takeIf { spokenFront.isNotEmpty() }?.let { read -> { ReadAloudButton(read, spokenFront) } },
                    )
                }
                if (isCloze) {
                    OutlinedButton(
                        onClick = {
                            val next = ClozeText.nextClozeNumber(draft.front)
                            val prefix = if (draft.front.isEmpty() || draft.front.endsWith(" ") || draft.front.endsWith("\n")) "" else " "
                            change(draft.copy(front = "${draft.front}$prefix{{c$next::}}"))
                        },
                    ) {
                        Text(stringResource(R.string.card_cloze_insert))
                    }
                }
            }
            val backMissing = showProblems && CardProblem.BackMissing in problems
            DirectedBy(draft.back) {
                OutlinedTextField(
                    value = draft.back,
                    onValueChange = { change(draft.copy(back = it)) },
                    label = { Text(stringResource(if (isCloze) R.string.card_cloze_back else R.string.card_back)) },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = backMissing || CardProblem.BackTooLong in problems,
                    supportingText = {
                        if (backMissing) Text(stringResource(R.string.card_back_missing)) else LengthHint(InputText.lengthOf(clean.back), Card.BACK_MAX)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (isCloze) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = draft.strictMarks, role = Role.Checkbox) { change(draft.copy(strictMarks = it)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = draft.strictMarks, onCheckedChange = null)
                        Text(stringResource(R.string.card_strict_marks), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
                    }
                    Text(
                        stringResource(R.string.card_strict_marks_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DirectedBy(draft.answerChips) {
                        OutlinedTextField(
                            value = draft.answerChips,
                            onValueChange = { change(draft.copy(answerChips = it)) },
                            label = { Text(stringResource(R.string.card_answer_chips)) },
                            singleLine = true,
                            isError = CardProblem.ChipsTooLong in problems,
                            supportingText = {
                                if (CardProblem.ChipsTooLong in problems) {
                                    LengthHint(InputText.lengthOf(clean.answerChips), Card.CHIPS_MAX)
                                } else {
                                    Text(stringResource(R.string.card_answer_chips_hint))
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(AnswerChips.CASE_ENDINGS_LATIN, AnswerChips.CASE_ENDINGS_ARABIC).forEach { preset ->
                            ChoiceChip(preset, chosen = clean.answerChips == preset) {
                                change(draft.copy(answerChips = if (clean.answerChips == preset) "" else preset))
                            }
                        }
                    }
                }
            }
            DirectedBy(draft.transcription) {
                OutlinedTextField(
                    value = draft.transcription,
                    onValueChange = { change(draft.copy(transcription = it)) },
                    label = { Text(stringResource(R.string.card_transcription)) },
                    singleLine = true,
                    isError = CardProblem.TranscriptionTooLong in problems,
                    supportingText = { LengthHint(InputText.lengthOf(clean.transcription), Card.TRANSCRIPTION_MAX) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            DirectedBy(draft.note) {
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = { change(draft.copy(note = it)) },
                    label = { Text(stringResource(R.string.card_note)) },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = CardProblem.NoteTooLong in problems,
                    supportingText = { LengthHint(InputText.lengthOf(clean.note), Card.NOTE_MAX) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Not while its language shows no roots; one saved stays (#172).
            if (rootsShown) {
                Column {
                    DirectedBy(draft.root) {
                        OutlinedTextField(
                            value = draft.root,
                            onValueChange = { change(draft.copy(root = it)) },
                            label = { Text(stringResource(R.string.card_root)) },
                            singleLine = true,
                            isError = CardProblem.RootTooLong in problems,
                            supportingText = { LengthHint(InputText.lengthOf(clean.root), Card.ROOT_MAX) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    RootFamilyLine(family, onOpen = onOpenCard)
                }
            }
            // Told only once both are there: a sentence without its front is no gap to fill.
            val exampleWithoutFront = !isCloze && InputText.isVisible(clean.example) && InputText.isVisible(clean.front) &&
                ExampleSentence.wordIn(clean.example, clean.front) == null
            DirectedBy(draft.example) {
                OutlinedTextField(
                    value = draft.example,
                    onValueChange = { change(draft.copy(example = it)) },
                    label = { Text(stringResource(R.string.card_example)) },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = CardProblem.ExampleTooLong in problems,
                    supportingText = {
                        if (exampleWithoutFront && CardProblem.ExampleTooLong !in problems) {
                            Text(stringResource(R.string.card_example_not_found))
                        } else {
                            LengthHint(InputText.lengthOf(clean.example), Card.EXAMPLE_MAX)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (SequenceCard.canBuildFromSentence(clean.example)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = draft.orderExample,
                            role = Role.Switch,
                            onValueChange = { change(draft.copy(orderExample = it)) },
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.card_order_example), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.card_order_example_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = draft.orderExample, onCheckedChange = null)
                }
            }
            if (topics.isNotEmpty() || draft.topicId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.card_topic), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip(stringResource(R.string.card_topic_none), chosen = draft.topicId == null) { change(draft.copy(topicId = null)) }
                        topics.forEach { topic ->
                            ChoiceChip(topic.name, chosen = draft.topicId == topic.id) { change(draft.copy(topicId = topic.id)) }
                        }
                    }
                    if (CardProblem.TopicNotOffered in problems) Problem(stringResource(R.string.card_topic_gone))
                }
            }
            if (!isCloze) {
                BothWaysField(draft.bothWays) { ticked ->
                    if (!ticked && reverseAsked && original?.bothWays == true) untickingReverse = true else change(draft.copy(bothWays = ticked))
                }
            }
        }
    }

    if (untickingReverse) {
        AlertDialog(
            onDismissRequest = { untickingReverse = false },
            title = { Text(stringResource(R.string.card_both_ways_off_title)) },
            text = { Text(stringResource(R.string.card_both_ways_off_text)) },
            confirmButton = {
                TextButton(onClick = {
                    untickingReverse = false
                    change(draft.copy(bothWays = false))
                }) { Text(stringResource(R.string.card_both_ways_off)) }
            },
            dismissButton = { TextButton(onClick = { untickingReverse = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (deleting && cardId != null) {
        val shownDelete = (original ?: draft).cleaned().let {
            if (it.kind == CardKind.Cloze) ClozeText.parse(it.front).plainText else it.front
        }
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.card_delete_title)) },
            text = { Text(stringResource(R.string.card_delete_text, shownDelete)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launchNow {
                        flashcards.delete(cardId)
                        onClose()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * The bar of a new card: "Speichern und neue" ([onSaveNext]), which stays for the next card, beside "Speichern"
 * ([onSave]), as [SaveBar] has it alone; neither while [enabled] is not.
 */
@Composable
private fun NewCardSaveBar(onSaveNext: () -> Unit, onSave: () -> Unit, enabled: Boolean) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // One line each even at a large font size.
            OutlinedButton(onClick = onSaveNext, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.card_save_next), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = onSave, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.save), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How long after the last key of the front the editor looks whether another card has it, in milliseconds. */
private const val TAKEN_CHECK_DELAY_MS = 300L

