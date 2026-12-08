package de.emilyshub.ui.learning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.learning.CardSummary
import de.emilyshub.learning.ClozeText
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningSelection
import de.emilyshub.learning.LearningTopic
import de.emilyshub.learning.TopicSaveResult
import de.emilyshub.learning.TopicSummary
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * Page for a single **Fach** in **Lernen** (#197) with two tabs: **Themen** and **Karten**.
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
    onPractice: (RoundOptions) -> Unit,
    onPractiseSelection: (LearningSelection) -> Unit,
    onBack: () -> Unit,
) {
    val subject by remember(learning, subjectId) { learning.observeSubject(subjectId) }.collectAsState(initial = null)
    val topics by remember(learning, subjectId) { learning.observeTopics(subjectId) }.collectAsState(initial = emptyList())
    val cards by remember(learning, subjectId) { learning.observeCards(subjectId) }.collectAsState(initial = emptyList())
    val workload by remember(learning, day, subjectId) {
        day.dates()
            .flatMapLatest(learning::observeHomeWorkloads)
            .map { list -> list.firstOrNull { it.subject.id == subjectId } }
    }.collectAsState(initial = null)

    var selectedTab by rememberSaveable { mutableIntStateOf(if (initialCardsTab) TAB_CARDS else TAB_TOPICS) }
    var createTopicOpen by rememberSaveable { mutableStateOf(false) }
    var renamingTopic by remember { mutableStateOf<LearningTopic?>(null) }
    var deletingTopic by remember { mutableStateOf<LearningTopic?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(subject?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
        floatingActionButton = {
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
            }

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

            if (selectedTab == TAB_TOPICS) {
                TopicsTab(
                    topics = topics,
                    onToggleDone = { topic -> scope.launchNow { learning.setTopicDone(topic.id, !topic.done) } },
                    onPractiseTopic = { topic -> onPractiseSelection(LearningSelection.Topic(topic.id)) },
                    onRename = { renamingTopic = it },
                    onDelete = { deletingTopic = it },
                )
            } else {
                CardsTab(
                    cards = cards,
                    onOpenCard = onOpenCard,
                )
            }
        }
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

    renamingTopic?.let { topic ->
        TopicNameDialog(
            title = stringResource(R.string.learning_topic_rename),
            initialName = topic.name,
            onDismiss = { renamingTopic = null },
            onConfirm = { learning.renameTopic(topic.id, it) },
            onSaved = { renamingTopic = null },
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
private fun TopicsTab(
    topics: List<TopicSummary>,
    onToggleDone: (LearningTopic) -> Unit,
    onPractiseTopic: (LearningTopic) -> Unit,
    onRename: (LearningTopic) -> Unit,
    onDelete: (LearningTopic) -> Unit,
) {
    if (topics.isEmpty()) {
        PlaceholderScreen(stringResource(R.string.learning_topics_empty), PaddingValues())
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp).plusFabSpace(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(topics, key = { it.topic.id }) { summary ->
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
                            onCheckedChange = { onToggleDone(summary.topic) },
                            modifier = Modifier.semantics { contentDescription = toggleDescription },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = summary.topic.name,
                                style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (summary.topic.done) TextDecoration.LineThrough else TextDecoration.None,
                            )
                            if (summary.subquestionCount > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.learning_card_sure_ratio,
                                        summary.sureCount,
                                        summary.subquestionCount,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.learning_more_options))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_topic_rename)) },
                                    onClick = {
                                        menuOpen = false
                                        onRename(summary.topic)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.learning_topic_delete)) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete(summary.topic)
                                    },
                                )
                            }
                        }
                    }
                    if (summary.subquestionCount > 0) {
                        OutlinedButton(
                            onClick = { onPractiseTopic(summary.topic) },
                            modifier = Modifier.padding(start = 12.dp),
                        ) {
                            Text(stringResource(R.string.learning_topic_practise))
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
    onOpenCard: (Long) -> Unit,
) {
    if (cards.isEmpty()) {
        PlaceholderScreen(stringResource(R.string.learning_cards_empty), PaddingValues())
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp).plusFabSpace(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(cards, key = { it.card.id }) { summary ->
            val preview = remember(summary.card.text) { ClozeText.parse(summary.card.text).plainText }
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenCard(summary.card.id) },
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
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
