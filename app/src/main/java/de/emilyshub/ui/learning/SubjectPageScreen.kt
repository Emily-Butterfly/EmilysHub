package de.emilyshub.ui.learning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.learning.CardSummary
import de.emilyshub.learning.ClozeText
import de.emilyshub.learning.InactiveCardItem
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningExam
import de.emilyshub.learning.LearningExamDraft
import de.emilyshub.learning.LearningExamPace
import de.emilyshub.learning.LearningExamSaveResult
import de.emilyshub.learning.LearningExamStatus
import de.emilyshub.learning.LearningFile
import de.emilyshub.learning.LearningKeyword
import de.emilyshub.learning.LearningSelection
import de.emilyshub.learning.LearningTopic
import de.emilyshub.learning.LearningTopicGroup
import de.emilyshub.learning.LearningTopicsPlan
import de.emilyshub.learning.TopicSaveResult
import de.emilyshub.learning.TopicSummary
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.fields.DateDialog
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.numericDate
import de.emilyshub.ui.plusFabSpace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import kotlin.math.absoluteValue

/**
 * Page for a single **Fach** in **Lernen** (#197, #198) with three tabs:
 * **Themen** (with exams & pace), **Karten** (with topic/Schlagwort/Hakt filters & "Schlagwort üben"),
 * and **Auswertung**.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun SubjectPageScreen(
    learning: Learning,
    day: Day,
    subjectId: Long,
    initialCardsTab: Boolean = false,
    onCreateCard: (Long) -> Unit,
    onOpenCard: (Long) -> Unit,
    onOpenGenerators: () -> Unit = {},
    onPractice: (RoundOptions) -> Unit,
    onPractiseSelection: (LearningSelection) -> Unit,
    onPractiseKeyword: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val subject by remember(learning, subjectId) { learning.observeSubject(subjectId) }.collectAsState(initial = null)
    val topicsPlan by remember(learning, day, subjectId) {
        day.dates().flatMapLatest { d -> learning.observeTopicsPlan(subjectId, d) }
    }.collectAsState(initial = null)
    val topics by remember(learning, subjectId) { learning.observeTopics(subjectId) }.collectAsState(initial = emptyList())
    val cards by remember(learning, subjectId) { learning.observeCards(subjectId) }.collectAsState(initial = emptyList())
    val inactiveCards by remember(learning, subjectId) { learning.observeInactiveCards(subjectId) }.collectAsState(initial = emptyList())
    val keywords by remember(learning) { learning.observeKeywords() }.collectAsState(initial = emptyList())
    val evaluation by remember(learning, day, subjectId) {
        day.dates().flatMapLatest { d -> learning.observeEvaluation(subjectId, d) }
    }.collectAsState(initial = null)
    val workload by remember(learning, day, subjectId) {
        day.dates()
            .flatMapLatest(learning::observeHomeWorkloads)
            .map { list -> list.firstOrNull { it.subject.id == subjectId } }
    }.collectAsState(initial = null)

    var selectedTab by rememberSaveable { mutableIntStateOf(if (initialCardsTab) TAB_CARDS else TAB_TOPICS) }
    var topicFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var keywordFilterId by rememberSaveable { mutableStateOf<Long?>(null) }
    var stuckOnly by rememberSaveable { mutableStateOf(false) }

    var createTopicOpen by rememberSaveable { mutableStateOf(false) }
    var createExamOpen by rememberSaveable { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<LearningExam?>(null) }
    var takingExam by remember { mutableStateOf<LearningExam?>(null) }
    var deletingExam by remember { mutableStateOf<LearningExam?>(null) }
    var renamingTopic by remember { mutableStateOf<LearningTopic?>(null) }
    var movingTopic by remember { mutableStateOf<LearningTopic?>(null) }
    var keywordsTopic by remember { mutableStateOf<LearningTopic?>(null) }
    var deletingTopic by remember { mutableStateOf<LearningTopic?>(null) }
    var subjectMenuOpen by remember { mutableStateOf(false) }
    var settingLimit by rememberSaveable { mutableStateOf(false) }
    var inactiveSearchOpen by rememberSaveable { mutableStateOf(false) }
    var pickedLearningFile by remember { mutableStateOf<LearningFile?>(null) }
    val scope = rememberCoroutineScope()
    val pickLearningFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launchNow {
                pickedLearningFile = learning.readLearningFile(uri.toString())
            }
        }
    }

    val archived = subject?.archived == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(subject?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { subjectMenuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = subjectMenuOpen, onDismissRequest = { subjectMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_generators_title)) },
                                onClick = {
                                    subjectMenuOpen = false
                                    onOpenGenerators()
                                },
                            )
                            if (!archived) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            subject?.dailyLimit?.let { stringResource(R.string.learning_limit_subject_value, it) }
                                                ?: stringResource(R.string.learning_limit_subject_none_value),
                                        )
                                    },
                                    onClick = {
                                        subjectMenuOpen = false
                                        settingLimit = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_file_sync)) },
                                onClick = {
                                    subjectMenuOpen = false
                                    pickLearningFile.launch(arrayOf("*/*"))
                                },
                            )
                            if (!archived && inactiveCards.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_inactive_search_open)) },
                                    onClick = {
                                        subjectMenuOpen = false
                                        inactiveSearchOpen = true
                                    },
                                )
                            }
                            if (!archived && cards.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_subject_deactivate_all)) },
                                    onClick = {
                                        subjectMenuOpen = false
                                        scope.launchNow { learning.setSubjectCardsArchived(subjectId, archived = true) }
                                    },
                                )
                            }
                            if (!archived && inactiveCards.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_subject_activate_all)) },
                                    onClick = {
                                        subjectMenuOpen = false
                                        scope.launchNow { learning.setSubjectCardsArchived(subjectId, archived = false) }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (selectedTab != TAB_EVALUATION) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == TAB_TOPICS) {
                            createTopicOpen = true
                        } else {
                            onCreateCard(subjectId)
                        }
                    },
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(
                            if (selectedTab == TAB_TOPICS) R.string.learning_topic_create else R.string.learning_card_create,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == TAB_TOPICS,
                    onClick = { selectedTab = TAB_TOPICS },
                    text = { Text(stringResource(R.string.learning_tab_topics)) },
                )
                Tab(
                    selected = selectedTab == TAB_CARDS,
                    onClick = { selectedTab = TAB_CARDS },
                    text = { Text(stringResource(R.string.learning_tab_cards)) },
                )
                Tab(
                    selected = selectedTab == TAB_EVALUATION,
                    onClick = { selectedTab = TAB_EVALUATION },
                    text = { Text(stringResource(R.string.learning_tab_evaluation)) },
                )
            }

            if (selectedTab != TAB_EVALUATION) {
                workload?.let { currentWorkload ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        SubjectWorkloadLine(
                            workload = currentWorkload,
                            onPractice = { onPractice(RoundOptions.Default) },
                            onSmallRound = { onPractice(RoundOptions.Small) },
                            onPractiseMissed = { onPractiseSelection(LearningSelection.Missed) },
                        )
                    }
                }
            }

            when (selectedTab) {
                TAB_TOPICS -> {
                    val plan = topicsPlan
                    if (plan != null) {
                        TopicsTab(
                            plan = plan,
                            archived = archived,
                            onCreateTopic = { createTopicOpen = true },
                            onCreateExam = { createExamOpen = true },
                            onEditExam = { editingExam = it },
                            onTakeExam = { takingExam = it },
                            onReopenExam = { exam -> scope.launchNow { learning.setExamTaken(exam.id, taken = false) } },
                            onDeleteExam = { deletingExam = it },
                            onPractiseExam = { exam -> onPractiseSelection(LearningSelection.Exam(exam.id)) },
                            onToggleDone = { topic -> scope.launchNow { learning.setTopicDone(topic.id, !topic.done) } },
                            onPractiseTopic = { topic -> onPractiseSelection(LearningSelection.Topic(topic.id)) },
                            onActivateTopicCards = { topic ->
                                scope.launchNow { learning.setTopicCardsArchived(topic.id, archived = false) }
                            },
                            onDeactivateTopicCards = { topic ->
                                scope.launchNow { learning.setTopicCardsArchived(topic.id, archived = true) }
                            },
                            onRenameTopic = { renamingTopic = it },
                            onMoveTopic = { movingTopic = it },
                            onTopicKeywords = { keywordsTopic = it },
                            onDeleteTopic = { deletingTopic = it },
                        )
                    }
                }
                TAB_CARDS -> CardsTab(
                    cards = cards,
                    inactiveCount = inactiveCards.size,
                    archived = archived,
                    topics = topics,
                    keywords = keywords,
                    topicFilterId = topicFilterId,
                    keywordFilterId = keywordFilterId,
                    stuckOnly = stuckOnly,
                    onTopicFilterChange = { topicFilterId = it },
                    onKeywordFilterChange = { keywordFilterId = it },
                    onStuckOnlyChange = { stuckOnly = it },
                    onPractiseKeyword = onPractiseKeyword,
                    onOpenCard = onOpenCard,
                    onOpenInactiveSearch = { inactiveSearchOpen = true },
                    onPractiseGenerator = { onPractiseSelection(LearningSelection.Generator(it)) },
                )
                else -> SubjectEvaluationTab(evaluation)
            }
        }
    }

    if (inactiveSearchOpen) {
        InactiveCardsSearchDialog(
            inactiveCards = inactiveCards,
            onActivateCard = { cardId ->
                scope.launchNow { learning.setCardArchived(cardId, archived = false) }
            },
            onDismiss = { inactiveSearchOpen = false },
        )
    }

    when (val file = pickedLearningFile) {
        null -> Unit
        is LearningFile.Read if file.cards.isNotEmpty() -> LearningFilePreviewDialog(
            learning = learning,
            subjectId = subjectId,
            read = file,
            onDismiss = { pickedLearningFile = null },
        )
        else -> LearningFileRefusedDialog(
            file = file,
            onDismiss = { pickedLearningFile = null },
        )
    }

    if (settingLimit) {
        LearningLimitDialog(
            title = R.string.learning_limit_subject,
            text = R.string.learning_limit_subject_text,
            current = subject?.dailyLimit,
            range = de.emilyshub.learning.LearningDailyLimits.PER_SUBJECT,
            onConfirm = { limit ->
                settingLimit = false
                scope.launchNow { learning.setSubjectDailyLimit(subjectId, limit) }
            },
            onDismiss = { settingLimit = false },
        )
    }

    if (createTopicOpen) {
        TopicNameDialog(
            title = stringResource(R.string.learning_topic_create),
            initialName = "",
            onDismiss = { createTopicOpen = false },
            onConfirm = { learning.createTopic(subjectId, it) },
            onSaved = { createTopicOpen = false },
        )
    }

    if (createExamOpen) {
        ExamDialog(
            title = stringResource(R.string.learning_exam_create),
            initialName = "",
            initialDate = day.today().plusDays(14),
            onDismiss = { createExamOpen = false },
            onConfirm = { draft -> learning.createExam(subjectId, draft) },
            onSaved = { createExamOpen = false },
        )
    }

    editingExam?.let { exam ->
        ExamDialog(
            title = stringResource(R.string.learning_exam_edit),
            initialName = exam.name,
            initialDate = exam.date,
            onDismiss = { editingExam = null },
            onConfirm = { draft -> learning.updateExam(exam.id, draft) },
            onSaved = { editingExam = null },
        )
    }

    takingExam?.let { exam ->
        TakeExamDialog(
            exam = exam,
            onDismiss = { takingExam = null },
            onConfirm = { result ->
                takingExam = null
                scope.launchNow { learning.setExamTaken(exam.id, taken = true, result = result) }
            },
        )
    }

    deletingExam?.let { exam ->
        AlertDialog(
            onDismissRequest = { deletingExam = null },
            title = { Text(stringResource(R.string.learning_exam_delete)) },
            text = { Text(stringResource(R.string.learning_exam_delete_body, exam.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingExam = null
                        scope.launchNow { learning.deleteExam(exam.id) }
                    },
                ) {
                    Text(stringResource(R.string.learning_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExam = null }) {
                    Text(stringResource(R.string.learning_cancel))
                }
            },
        )
    }

    renamingTopic?.let { topic ->
        TopicNameDialog(
            title = stringResource(R.string.learning_topic_rename),
            initialName = topic.name,
            onDismiss = { renamingTopic = null },
            onConfirm = { learning.renameTopic(topic.id, it) },
            onSaved = { renamingTopic = null },
        )
    }

    movingTopic?.let { topic ->
        val openExams = topicsPlan?.openExams.orEmpty()
        MoveTopicExamDialog(
            topic = topic,
            exams = openExams,
            onDismiss = { movingTopic = null },
            onConfirm = { examId ->
                movingTopic = null
                scope.launchNow { learning.moveTopicToExam(topic.id, examId) }
            },
        )
    }

    keywordsTopic?.let { topic ->
        TopicKeywordsDialog(
            learning = learning,
            topic = topic,
            keywords = keywords,
            onDismiss = { keywordsTopic = null },
        )
    }

    deletingTopic?.let { topic ->
        AlertDialog(
            onDismissRequest = { deletingTopic = null },
            title = { Text(stringResource(R.string.learning_topic_delete)) },
            text = { Text(stringResource(R.string.learning_topic_delete_body, topic.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTopic = null
                        scope.launchNow { learning.deleteTopic(topic.id) }
                    },
                ) {
                    Text(stringResource(R.string.learning_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTopic = null }) {
                    Text(stringResource(R.string.learning_cancel))
                }
            },
        )
    }
}

@Composable
internal fun learningExamStatusText(status: LearningExamStatus, withPace: Boolean = false): String {
    val days = status.days.toInt()
    val distance = when {
        days > 0 -> pluralStringResource(R.plurals.exam_days_left, days, days)
        days == 0 -> stringResource(R.string.exam_today)
        else -> pluralStringResource(R.plurals.exam_days_since, days.absoluteValue, days.absoluteValue)
    }
    val line = stringResource(
        R.string.exam_status,
        distance,
        stringResource(R.string.exam_open_topics, status.open, status.topics),
    )
    val pace = when (val p = status.pace.takeIf { withPace }) {
        is LearningExamPace.PerWeek -> pluralStringResource(R.plurals.exam_pace_per_week, p.topics, p.topics)
        is LearningExamPace.Total -> pluralStringResource(R.plurals.exam_pace_total, p.topics, p.topics)
        null -> return line
    }
    return stringResource(R.string.exam_status, line, pace)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicsTab(
    plan: LearningTopicsPlan,
    archived: Boolean,
    onCreateTopic: () -> Unit,
    onCreateExam: () -> Unit,
    onEditExam: (LearningExam) -> Unit,
    onTakeExam: (LearningExam) -> Unit,
    onReopenExam: (LearningExam) -> Unit,
    onDeleteExam: (LearningExam) -> Unit,
    onPractiseExam: (LearningExam) -> Unit,
    onToggleDone: (LearningTopic) -> Unit,
    onPractiseTopic: (LearningTopic) -> Unit,
    onActivateTopicCards: (LearningTopic) -> Unit,
    onDeactivateTopicCards: (LearningTopic) -> Unit,
    onRenameTopic: (LearningTopic) -> Unit,
    onMoveTopic: (LearningTopic) -> Unit,
    onTopicKeywords: (LearningTopic) -> Unit,
    onDeleteTopic: (LearningTopic) -> Unit,
) {
    var unfoldedTaken by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val isEmpty = plan.upcoming.isEmpty() && plan.taken.isEmpty() && plan.withoutExam.topics.isEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp).plusFabSpace(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.next?.let { next ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.exam_next, next.exam.name),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = learningExamStatusText(next, withPace = true),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (next.subquestionCount > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.learning_exam_subquestions,
                                        next.sureCount,
                                        next.subquestionCount,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCreateTopic) { Text(stringResource(R.string.learning_topic_create)) }
                    OutlinedButton(onClick = onCreateExam) { Text(stringResource(R.string.learning_exam_create)) }
                }
            }
        }

        if (isEmpty) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.learning_topics_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@LazyColumn
        }

        plan.upcoming.forEach { group ->
            examGroupSection(
                group = group,
                folded = false,
                onToggleFold = null,
                archived = archived,
                onEditExam = onEditExam,
                onTakeExam = onTakeExam,
                onReopenExam = onReopenExam,
                onDeleteExam = onDeleteExam,
                onPractiseExam = onPractiseExam,
                onToggleDone = onToggleDone,
                onPractiseTopic = onPractiseTopic,
                onActivateTopicCards = onActivateTopicCards,
                onDeactivateTopicCards = onDeactivateTopicCards,
                onRenameTopic = onRenameTopic,
                onMoveTopic = onMoveTopic,
                onTopicKeywords = onTopicKeywords,
                onDeleteTopic = onDeleteTopic,
            )
        }

        if (plan.withoutExam.topics.isNotEmpty() || plan.upcoming.isNotEmpty() || plan.taken.isNotEmpty()) {
            if (plan.upcoming.isNotEmpty() || plan.taken.isNotEmpty()) {
                item(key = "without_exam_header") {
                    Text(
                        text = stringResource(R.string.topics_without_exam),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { heading() },
                    )
                }
            }
            topicItems(
                topics = plan.withoutExam.topics,
                takenExam = false,
                archived = archived,
                onToggleDone = onToggleDone,
                onPractiseTopic = onPractiseTopic,
                onActivateTopicCards = onActivateTopicCards,
                onDeactivateTopicCards = onDeactivateTopicCards,
                onRenameTopic = onRenameTopic,
                onMoveTopic = onMoveTopic,
                onTopicKeywords = onTopicKeywords,
                onDeleteTopic = onDeleteTopic,
            )
        }

        if (plan.taken.isNotEmpty()) {
            item(key = "taken_header") {
                Text(
                    text = stringResource(R.string.learning_exam_taken_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .semantics { heading() },
                )
            }
            plan.taken.forEach { group ->
                val examId = checkNotNull(group.exam).exam.id
                val folded = examId !in unfoldedTaken
                examGroupSection(
                    group = group,
                    folded = folded,
                    onToggleFold = {
                        unfoldedTaken = if (folded) unfoldedTaken + examId else unfoldedTaken - examId
                    },
                    archived = archived,
                    onEditExam = onEditExam,
                    onTakeExam = onTakeExam,
                    onReopenExam = onReopenExam,
                    onDeleteExam = onDeleteExam,
                    onPractiseExam = onPractiseExam,
                    onToggleDone = onToggleDone,
                    onPractiseTopic = onPractiseTopic,
                    onActivateTopicCards = onActivateTopicCards,
                    onDeactivateTopicCards = onDeactivateTopicCards,
                    onRenameTopic = onRenameTopic,
                    onMoveTopic = onMoveTopic,
                    onTopicKeywords = onTopicKeywords,
                    onDeleteTopic = onDeleteTopic,
                )
            }
        }
    }
}

private fun LazyListScope.examGroupSection(
    group: LearningTopicGroup,
    folded: Boolean,
    onToggleFold: (() -> Unit)?,
    archived: Boolean,
    onEditExam: (LearningExam) -> Unit,
    onTakeExam: (LearningExam) -> Unit,
    onReopenExam: (LearningExam) -> Unit,
    onDeleteExam: (LearningExam) -> Unit,
    onPractiseExam: (LearningExam) -> Unit,
    onToggleDone: (LearningTopic) -> Unit,
    onPractiseTopic: (LearningTopic) -> Unit,
    onActivateTopicCards: (LearningTopic) -> Unit,
    onDeactivateTopicCards: (LearningTopic) -> Unit,
    onRenameTopic: (LearningTopic) -> Unit,
    onMoveTopic: (LearningTopic) -> Unit,
    onTopicKeywords: (LearningTopic) -> Unit,
    onDeleteTopic: (LearningTopic) -> Unit,
) {
    val status = checkNotNull(group.exam)
    val exam = status.exam
    item(key = "exam_${exam.id}") {
        var menuOpen by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onToggleFold != null) Modifier.clickable(onClick = onToggleFold) else Modifier),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${exam.name} · ${exam.date.numericDate()}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (exam.taken) {
                        val subtitle = buildList {
                            add(stringResource(R.string.exam_taken))
                            if (exam.result.isNotEmpty()) add(exam.result)
                        }.joinToString(" · ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = learningExamStatusText(status, withPace = false),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onToggleFold != null) {
                    IconButton(onClick = onToggleFold) {
                        Icon(
                            if (folded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                            contentDescription = null,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_about, exam.name))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.learning_exam_edit)) },
                            onClick = {
                                menuOpen = false
                                onEditExam(exam)
                            },
                        )
                        if (!exam.taken) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_exam_take)) },
                                onClick = {
                                    menuOpen = false
                                    onTakeExam(exam)
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_exam_reopen)) },
                                onClick = {
                                    menuOpen = false
                                    onReopenExam(exam)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.learning_exam_delete)) },
                            onClick = {
                                menuOpen = false
                                onDeleteExam(exam)
                            },
                        )
                    }
                }
            }
            if (!exam.taken && !archived && status.subquestionCount > 0) {
                OutlinedButton(onClick = { onPractiseExam(exam) }) {
                    Text(stringResource(R.string.learning_exam_practise))
                }
            }
        }
    }
    if (!folded) {
        topicItems(
            topics = group.topics,
            takenExam = exam.taken,
            archived = archived,
            onToggleDone = onToggleDone,
            onPractiseTopic = onPractiseTopic,
            onActivateTopicCards = onActivateTopicCards,
            onDeactivateTopicCards = onDeactivateTopicCards,
            onRenameTopic = onRenameTopic,
            onMoveTopic = onMoveTopic,
            onTopicKeywords = onTopicKeywords,
            onDeleteTopic = onDeleteTopic,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.topicItems(
    topics: List<TopicSummary>,
    takenExam: Boolean,
    archived: Boolean,
    onToggleDone: (LearningTopic) -> Unit,
    onPractiseTopic: (LearningTopic) -> Unit,
    onActivateTopicCards: (LearningTopic) -> Unit,
    onDeactivateTopicCards: (LearningTopic) -> Unit,
    onRenameTopic: (LearningTopic) -> Unit,
    onMoveTopic: (LearningTopic) -> Unit,
    onTopicKeywords: (LearningTopic) -> Unit,
    onDeleteTopic: (LearningTopic) -> Unit,
) {
    items(topics, key = { "topic_${it.topic.id}" }) { summary ->
        var menuOpen by remember { mutableStateOf(false) }
        val toggleDescription = stringResource(R.string.learning_topic_toggle_done)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Checkbox(
                        checked = summary.topic.done,
                        onCheckedChange = if (takenExam) null else ({ onToggleDone(summary.topic) }),
                        enabled = !takenExam,
                        modifier = Modifier.semantics { contentDescription = toggleDescription },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = summary.topic.name,
                            style = MaterialTheme.typography.titleMedium,
                            textDecoration = if (summary.topic.done) TextDecoration.LineThrough else TextDecoration.None,
                        )
                        val meta = buildList {
                            if (summary.subquestionCount > 0) {
                                add(
                                    stringResource(
                                        R.string.learning_card_sure_ratio,
                                        summary.sureCount,
                                        summary.subquestionCount,
                                    ),
                                )
                            }
                            if (summary.inactiveCardCount > 0) {
                                add(
                                    pluralStringResource(
                                        R.plurals.learning_topic_inactive_count,
                                        summary.inactiveCardCount,
                                        summary.inactiveCardCount,
                                    ),
                                )
                            }
                            if (summary.keywords.isNotEmpty()) {
                                add(summary.keywords.joinToString(", ") { it.name })
                            }
                        }.joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_about, summary.topic.name))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (!archived && summary.inactiveCardCount > 0) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_topic_activate_cards)) },
                                    onClick = {
                                        menuOpen = false
                                        onActivateTopicCards(summary.topic)
                                    },
                                )
                            }
                            if (!archived && summary.cardCount > 0) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_topic_deactivate_cards)) },
                                    onClick = {
                                        menuOpen = false
                                        onDeactivateTopicCards(summary.topic)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_topic_rename)) },
                                onClick = {
                                    menuOpen = false
                                    onRenameTopic(summary.topic)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_topic_assign_exam)) },
                                onClick = {
                                    menuOpen = false
                                    onMoveTopic(summary.topic)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_topic_keywords)) },
                                onClick = {
                                    menuOpen = false
                                    onTopicKeywords(summary.topic)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.learning_topic_delete)) },
                                onClick = {
                                    menuOpen = false
                                    onDeleteTopic(summary.topic)
                                },
                            )
                        }
                    }
                }
                if (!archived && (summary.subquestionCount > 0 || summary.inactiveCardCount > 0)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 12.dp),
                    ) {
                        if (summary.subquestionCount > 0) {
                            OutlinedButton(onClick = { onPractiseTopic(summary.topic) }) {
                                Text(stringResource(R.string.learning_topic_practise))
                            }
                        }
                        if (summary.inactiveCardCount > 0) {
                            OutlinedButton(onClick = { onActivateTopicCards(summary.topic) }) {
                                Text(stringResource(R.string.learning_topic_activate_cards))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsTab(
    cards: List<CardSummary>,
    inactiveCount: Int,
    archived: Boolean,
    topics: List<TopicSummary>,
    keywords: List<LearningKeyword>,
    topicFilterId: Long?,
    keywordFilterId: Long?,
    stuckOnly: Boolean,
    onTopicFilterChange: (Long?) -> Unit,
    onKeywordFilterChange: (Long?) -> Unit,
    onStuckOnlyChange: (Boolean) -> Unit,
    onPractiseKeyword: (Long) -> Unit,
    onOpenCard: (Long) -> Unit,
    onOpenInactiveSearch: () -> Unit,
    onPractiseGenerator: (Long) -> Unit,
) {
    if (cards.isEmpty()) {
        if (inactiveCount > 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.learning_cards_inactive_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!archived) {
                    OutlinedButton(onClick = onOpenInactiveSearch) {
                        Text("${stringResource(R.string.learning_inactive_search_open)} ($inactiveCount)")
                    }
                }
            }
        } else {
            PlaceholderScreen(stringResource(R.string.learning_cards_empty), PaddingValues())
        }
        return
    }
    val visibleTopics = remember(topics) {
        topics.filterNot { it.cardCount == 0 && it.inactiveCardCount > 0 }
    }
    val activeTopicId = topicFilterId?.takeIf { id -> visibleTopics.any { it.topic.id == id } }
    val activeKeywordId = keywordFilterId?.takeIf { id -> keywords.any { it.id == id } }

    val filtered = remember(cards, activeTopicId, activeKeywordId, stuckOnly) {
        cards.filter { summary ->
            (activeTopicId == null || summary.card.topicId == activeTopicId) &&
                (activeKeywordId == null || summary.keywords.any { it.id == activeKeywordId }) &&
                (!stuckOnly || summary.stuck)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp).plusFabSpace(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!archived && inactiveCount > 0) {
                    OutlinedButton(onClick = onOpenInactiveSearch) {
                        Text("${stringResource(R.string.learning_inactive_search_open)} ($inactiveCount)")
                    }
                }
                if (visibleTopics.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = activeTopicId == null,
                            onClick = { onTopicFilterChange(null) },
                            label = { Text(stringResource(R.string.learning_filter_all_topics)) },
                        )
                        visibleTopics.forEach { summary ->
                            FilterChip(
                                selected = activeTopicId == summary.topic.id,
                                onClick = {
                                    onTopicFilterChange(if (activeTopicId == summary.topic.id) null else summary.topic.id)
                                },
                                label = { Text(summary.topic.name) },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = stuckOnly,
                        onClick = { onStuckOnlyChange(!stuckOnly) },
                        label = { Text(stringResource(R.string.learning_filter_stuck)) },
                    )
                    if (keywords.isNotEmpty()) {
                        FilterChip(
                            selected = activeKeywordId == null,
                            onClick = { onKeywordFilterChange(null) },
                            label = { Text(stringResource(R.string.learning_filter_all_keywords)) },
                        )
                        keywords.forEach { kw ->
                            FilterChip(
                                selected = activeKeywordId == kw.id,
                                onClick = {
                                    onKeywordFilterChange(if (activeKeywordId == kw.id) null else kw.id)
                                },
                                label = { Text(kw.name) },
                            )
                        }
                    }
                }
                if (activeKeywordId != null) {
                    OutlinedButton(onClick = { onPractiseKeyword(activeKeywordId) }) {
                        Text(stringResource(R.string.learning_keyword_practise))
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "filtered_empty") {
                Text(
                    text = stringResource(R.string.learning_cards_filtered_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            items(filtered, key = { it.card.id }) { summary ->
                val isGenerator = summary.card.kind == de.emilyshub.learning.LearningCard.KIND_GENERATOR
                val isSequence = summary.card.kind == de.emilyshub.learning.LearningCard.KIND_SEQUENCE
                val preview = remember(summary.card.text, isGenerator, isSequence) {
                    when {
                        isGenerator -> summary.card.text
                        isSequence -> de.emilyshub.learningcore.SequenceCard.parse(summary.card.text)?.plainText
                            ?: summary.card.text
                        else -> ClozeText.parse(summary.card.text).plainText
                    }
                }
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val genSub = if (isGenerator) summary.activeSubquestions.firstOrNull() else null
                            if (genSub != null) {
                                onPractiseGenerator(genSub.id)
                            } else {
                                onOpenCard(summary.card.id)
                            }
                        },
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            if (isGenerator) add(stringResource(R.string.learning_generator_badge))
                            summary.topicName?.let { add(it) }
                            if (summary.totalSubquestions == 1) {
                                if (summary.sureCount == 1) add(stringResource(R.string.learning_card_sure_single))
                            } else if (summary.totalSubquestions > 1) {
                                add(
                                    stringResource(
                                        R.string.learning_card_sure_ratio,
                                        summary.sureCount,
                                        summary.totalSubquestions,
                                    ),
                                )
                            }
                            if (summary.stuck) add(stringResource(R.string.learning_card_stuck))
                            if (summary.keywords.isNotEmpty()) {
                                add(summary.keywords.joinToString(", ") { it.name })
                            }
                            if (summary.card.source.isNotEmpty()) add(summary.card.source)
                            if (summary.card.edition.isNotEmpty()) add(summary.card.edition)
                        }.joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamDialog(
    title: String,
    initialName: String,
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: suspend (LearningExamDraft) -> LearningExamSaveResult,
    onSaved: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var date by rememberSaveable { mutableStateOf(initialDate) }
    var datePickerOpen by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.learning_exam_name)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { err -> { Text(stringResource(err)) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = { datePickerOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${stringResource(R.string.learning_exam_date)}: ${date.numericDate()}")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        when (onConfirm(LearningExamDraft(name = name, date = date))) {
                            is LearningExamSaveResult.Saved -> onSaved()
                            LearningExamSaveResult.Blank -> error = R.string.learning_exam_blank
                            LearningExamSaveResult.TooLong -> error = R.string.learning_exam_too_long
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )

    if (datePickerOpen) {
        DateDialog(
            initial = date,
            onConfirm = {
                date = it
                datePickerOpen = false
            },
            onDismiss = { datePickerOpen = false },
        )
    }
}

@Composable
private fun TakeExamDialog(
    exam: LearningExam,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var result by rememberSaveable { mutableStateOf(exam.result) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_exam_take_title)) },
        text = {
            OutlinedTextField(
                value = result,
                onValueChange = { result = it },
                label = { Text(stringResource(R.string.learning_exam_result_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(result) }) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )
}

@Composable
private fun MoveTopicExamDialog(
    topic: LearningTopic,
    exams: List<LearningExam>,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    var chosen by rememberSaveable(topic.id) { mutableStateOf(topic.examId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_topic_assign_exam)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { chosen = null },
                ) {
                    RadioButton(selected = chosen == null, onClick = { chosen = null })
                    Text(stringResource(R.string.topics_without_exam))
                }
                exams.forEach { exam ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { chosen = exam.id },
                    ) {
                        RadioButton(selected = chosen == exam.id, onClick = { chosen = exam.id })
                        Text("${exam.name} (${exam.date.numericDate()})")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(chosen) }) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )
}

@Composable
private fun TopicKeywordsDialog(
    learning: Learning,
    topic: LearningTopic,
    keywords: List<LearningKeyword>,
    onDismiss: () -> Unit,
) {
    var selected by rememberSaveable(topic.id) { mutableStateOf<Set<Long>>(emptySet()) }
    var loaded by rememberSaveable(topic.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(topic.id) {
        if (!loaded) {
            selected = learning.topicKeywordIds(topic.id)
            loaded = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_topic_keywords)) },
        text = {
            KeywordPickerSection(
                keywords = keywords,
                selectedIds = selected,
                onToggle = { id -> selected = if (id in selected) selected - id else selected + id },
                onCreateKeyword = { learning.createKeyword(it) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        learning.setTopicKeywords(topic.id, selected)
                        onDismiss()
                    }
                },
            ) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )
}

@Composable
private fun TopicNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> TopicSaveResult,
    onSaved: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text(stringResource(R.string.learning_topic_name)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { err -> { Text(stringResource(err)) } },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        when (onConfirm(name)) {
                            is TopicSaveResult.Saved -> onSaved()
                            TopicSaveResult.Blank -> error = R.string.learning_topic_blank
                            TopicSaveResult.Duplicate -> error = R.string.learning_topic_duplicate
                            TopicSaveResult.TooLong -> error = R.string.learning_topic_too_long
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.learning_cancel))
            }
        },
    )
}

private const val TAB_TOPICS = 0
private const val TAB_CARDS = 1
private const val TAB_EVALUATION = 2
private const val INACTIVE_SEARCH_RENDER_LIMIT = 100

/**
 * Dialog to search within a subject's inactive (archived) cards and activate individual cards (#216).
 */
@Composable
private fun InactiveCardsSearchDialog(
    inactiveCards: List<InactiveCardItem>,
    onActivateCard: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(inactiveCards, query) {
        val tokens = InputText.searchable(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            inactiveCards
        } else {
            inactiveCards.filter { item -> tokens.all { token -> item.searchable.contains(token) } }
        }
    }
    val visible = remember(matches) { matches.take(INACTIVE_SEARCH_RENDER_LIMIT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learning_inactive_search_title, inactiveCards.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.learning_inactive_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (matches.size > visible.size) {
                    Text(
                        text = stringResource(R.string.learning_inactive_search_showing, visible.size, matches.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (visible.isEmpty()) {
                    Text(
                        text = stringResource(R.string.learning_inactive_search_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = { it.id }) { item ->
                            ElevatedCard(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.preview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOfNotNull(
                                        item.topicName,
                                        item.source.ifEmpty { null },
                                        item.edition.ifEmpty { null },
                                    ).joinToString(" · ")
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(onClick = { onActivateCard(item.id) }) {
                                        Text(stringResource(R.string.learning_inactive_card_activate))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
        },
    )
}

