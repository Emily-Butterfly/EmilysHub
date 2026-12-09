package de.emilyshub.ui.learning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.learning.Learning
import de.emilyshub.learning.Subject
import de.emilyshub.learning.SubjectFolder
import de.emilyshub.learning.SubjectSaveResult
import de.emilyshub.learning.SubjectWorkload
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.learningcore.SMALL_ROUND_SIZE
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Top-bar menu for **Lernen** under Sonstiges (#197, #198, #199): opens subject management, **Schlagwörter**
 * management, and the overall Lernen daily limit after a break (strictly separate from Sprachen).
 */
@Composable
fun LearningMenu(
    learning: Learning,
    onManageSubjects: () -> Unit,
    onManageKeywords: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var settingLimit by rememberSaveable { mutableStateOf(false) }
    val overall by remember(learning) { learning.observeOverallLimit() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.learning_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.learning_subjects_manage)) },
                onClick = {
                    expanded = false
                    onManageSubjects()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.learning_keywords_manage)) },
                onClick = {
                    expanded = false
                    onManageKeywords()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        overall?.let { stringResource(R.string.learning_limit_overall_value, it) }
                            ?: stringResource(R.string.learning_limit_overall_none_value),
                    )
                },
                onClick = {
                    expanded = false
                    settingLimit = true
                },
            )
        }
    }
    if (settingLimit) {
        LearningLimitDialog(
            title = R.string.learning_limit_overall,
            text = R.string.learning_limit_overall_text,
            current = overall,
            range = de.emilyshub.learning.LearningDailyLimits.OVERALL,
            onConfirm = { limit ->
                settingLimit = false
                scope.launchNow { learning.setOverallLimit(limit) }
            },
            onDismiss = { settingLimit = false },
        )
    }
}

/**
 * Start page of **Lernen** under Sonstiges (CONTEXT.md; #197, #198, #216):
 * shows pinned subjects at the top, nestable folders & active **Fächer** with today's due and new Teilfragen separately
 * and direct "Üben" / "5 Teilfragen" / "Nicht gewusste üben" actions, plus a collapsed, searchable cross-subject
 * **Schlagwörter** section at the bottom. Archived subjects are excluded.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalLayoutApi::class)
@Composable
fun LearningHomeScreen(
    learning: Learning,
    day: Day,
    contentPadding: PaddingValues,
    onOpenSubject: (Long) -> Unit,
    onPractice: (Long, RoundOptions) -> Unit,
    onPractiseMissed: (Long) -> Unit,
    onPractiseKeyword: (Long) -> Unit,
) {
    val workloads by remember(learning, day) {
        day.dates().flatMapLatest(learning::observeHomeWorkloads)
    }.collectAsState(initial = null)
    val folders by remember(learning) { learning.observeFolders() }.collectAsState(initial = emptyList())
    val keywords by remember(learning) { learning.observeKeywords() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var currentFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var keywordsExpanded by rememberSaveable { mutableStateOf(false) }
    var keywordQuery by rememberSaveable { mutableStateOf("") }

    var createSubjectOpen by rememberSaveable { mutableStateOf(false) }
    var createFolderOpen by rememberSaveable { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<SubjectFolder?>(null) }
    var movingFolder by remember { mutableStateOf<SubjectFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<SubjectFolder?>(null) }
    var movingSubject by remember { mutableStateOf<Subject?>(null) }

    val activeFolderId = currentFolderId?.takeIf { id -> folders.any { it.id == id } }
    val breadcrumb = remember(folders, activeFolderId) { folderPath(folders, activeFolderId) }
    val currentFolders = remember(folders, activeFolderId) {
        folders.filter { it.parentId == activeFolderId }
    }
    val filteredKeywords = remember(keywords, keywordQuery) {
        val needle = InputText.searchable(keywordQuery)
        if (needle.isEmpty()) keywords else keywords.filter { InputText.searchable(it.name).contains(needle) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        val list = workloads
        when {
            list == null -> Unit
            list.isEmpty() && folders.isEmpty() ->
                PlaceholderScreen(stringResource(R.string.learning_empty), PaddingValues())
            else -> {
                val pinnedWorkloads = remember(list) { list.filter { it.subject.pinned } }
                val currentWorkloads = remember(list, activeFolderId) {
                    list.filter { w ->
                        w.subject.folderId == activeFolderId &&
                            (activeFolderId != null || !w.subject.pinned)
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp).plusFabSpace(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "folder_bar") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (activeFolderId != null) {
                                IconButton(
                                    onClick = {
                                        currentFolderId = breadcrumb.dropLast(1).lastOrNull()?.id
                                    },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.learning_folder_up),
                                    )
                                }
                                Text(
                                    text = breadcrumb.joinToString(" / ") { it.name },
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { heading() },
                                )
                            } else {
                                Box(Modifier.weight(1f))
                            }
                            OutlinedButton(onClick = { createFolderOpen = true }) {
                                Text(stringResource(R.string.learning_folder_create))
                            }
                        }
                    }

                    if (activeFolderId == null && pinnedWorkloads.isNotEmpty()) {
                        item(key = "pinned_header") {
                            Text(
                                text = stringResource(R.string.learning_pinned_section),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        items(pinnedWorkloads, key = { "pinned_${it.subject.id}" }) { workload ->
                            SubjectHomeCard(
                                workload = workload,
                                folderHint = workload.subject.folderId?.let { folderPathLabel(folders, it) },
                                onOpen = { onOpenSubject(workload.subject.id) },
                                onPractice = { onPractice(workload.subject.id, RoundOptions.Default) },
                                onSmallRound = { onPractice(workload.subject.id, RoundOptions.Small) },
                                onPractiseMissed = { onPractiseMissed(workload.subject.id) },
                                onTogglePin = {
                                    scope.launchNow {
                                        learning.setSubjectPinned(workload.subject.id, !workload.subject.pinned)
                                    }
                                },
                                onMove = { movingSubject = workload.subject },
                            )
                        }
                    }

                    items(currentFolders, key = { "folder_${it.id}" }) { folder ->
                        val childFolderCount = folders.count { it.parentId == folder.id }
                        val childSubjectCount = list.count { it.subject.folderId == folder.id }
                        FolderHomeCard(
                            folder = folder,
                            childFolderCount = childFolderCount,
                            childSubjectCount = childSubjectCount,
                            onOpen = { currentFolderId = folder.id },
                            onRename = { renamingFolder = folder },
                            onMove = { movingFolder = folder },
                            onDelete = { deletingFolder = folder },
                        )
                    }

                    items(currentWorkloads, key = { it.subject.id }) { workload ->
                        SubjectHomeCard(
                            workload = workload,
                            folderHint = null,
                            onOpen = { onOpenSubject(workload.subject.id) },
                            onPractice = { onPractice(workload.subject.id, RoundOptions.Default) },
                            onSmallRound = { onPractice(workload.subject.id, RoundOptions.Small) },
                            onPractiseMissed = { onPractiseMissed(workload.subject.id) },
                            onTogglePin = {
                                scope.launchNow {
                                    learning.setSubjectPinned(workload.subject.id, !workload.subject.pinned)
                                }
                            },
                            onMove = { movingSubject = workload.subject },
                        )
                    }

                    if (activeFolderId != null && currentFolders.isEmpty() && currentWorkloads.isEmpty()) {
                        item(key = "folder_empty") {
                            Text(
                                text = stringResource(R.string.learning_folder_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (keywords.isNotEmpty()) {
                        item(key = "keywords") {
                            ElevatedCard(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { keywordsExpanded = !keywordsExpanded },
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.learning_keywords_title)} (${keywords.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier
                                                .weight(1f)
                                                .semantics { heading() },
                                        )
                                        Icon(
                                            imageVector = if (keywordsExpanded) {
                                                Icons.Filled.KeyboardArrowUp
                                            } else {
                                                Icons.Filled.KeyboardArrowDown
                                            },
                                            contentDescription = stringResource(R.string.learning_keywords_toggle),
                                        )
                                    }
                                    if (keywordsExpanded) {
                                        OutlinedTextField(
                                            value = keywordQuery,
                                            onValueChange = { keywordQuery = it },
                                            label = { Text(stringResource(R.string.learning_keywords_search)) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        if (filteredKeywords.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.learning_keywords_search_empty),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                filteredKeywords.forEach { kw ->
                                                    OutlinedButton(onClick = { onPractiseKeyword(kw.id) }) {
                                                        Text(kw.name)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { createSubjectOpen = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.learning_subject_create))
        }
    }

    if (createSubjectOpen) {
        SubjectNameDialog(
            title = stringResource(R.string.learning_subject_create),
            initialName = "",
            onDismiss = { createSubjectOpen = false },
            onConfirm = { name -> learning.createSubject(name, folderId = activeFolderId) },
            onSaved = { createSubjectOpen = false },
        )
    }

    if (createFolderOpen) {
        FolderNameDialog(
            title = stringResource(R.string.learning_folder_create),
            initialName = "",
            onDismiss = { createFolderOpen = false },
            onConfirm = { name -> learning.createFolder(name, parentId = activeFolderId) },
            onSaved = { createFolderOpen = false },
        )
    }

    renamingFolder?.let { target ->
        FolderNameDialog(
            title = stringResource(R.string.learning_folder_rename),
            initialName = target.name,
            onDismiss = { renamingFolder = null },
            onConfirm = { name -> learning.renameFolder(target.id, name) },
            onSaved = { renamingFolder = null },
        )
    }

    movingFolder?.let { target ->
        ChooseFolderDialog(
            title = stringResource(R.string.learning_folder_move),
            folders = folders,
            currentFolderId = target.parentId,
            excludedFolderIds = folderSubtreeIds(folders, target.id),
            onDismiss = { movingFolder = null },
            onConfirm = { newParent ->
                movingFolder = null
                scope.launchNow { learning.moveFolder(target.id, newParent) }
            },
        )
    }

    deletingFolder?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            title = { Text(stringResource(R.string.learning_folder_delete)) },
            text = { Text(stringResource(R.string.learning_folder_delete_body, target.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingFolder = null
                        if (currentFolderId == target.id) currentFolderId = target.parentId
                        scope.launchNow { learning.deleteFolder(target.id) }
                    },
                ) { Text(stringResource(R.string.learning_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }) { Text(stringResource(R.string.learning_cancel)) }
            },
        )
    }

    movingSubject?.let { target ->
        ChooseFolderDialog(
            title = stringResource(R.string.learning_subject_move),
            folders = folders,
            currentFolderId = target.folderId,
            onDismiss = { movingSubject = null },
            onConfirm = { newFolderId ->
                movingSubject = null
                scope.launchNow { learning.setSubjectFolder(target.id, newFolderId) }
            },
        )
    }
}

@Composable
private fun FolderHomeCard(
    folder: SubjectFolder,
    childFolderCount: Int,
    childSubjectCount: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.List,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                val meta = buildList {
                    if (childFolderCount > 0) add("$childFolderCount Ordner")
                    if (childSubjectCount > 0) add("$childSubjectCount ${if (childSubjectCount == 1) "Fach" else "Fächer"}")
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
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_about, folder.name))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_folder_rename)) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_folder_move)) },
                        onClick = {
                            menuOpen = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_folder_delete)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SubjectHomeCard(
    workload: SubjectWorkload,
    folderHint: String?,
    onOpen: () -> Unit,
    onPractice: () -> Unit,
    onSmallRound: () -> Unit,
    onPractiseMissed: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (workload.subject.pinned) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.learning_pinned_section),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = workload.subject.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!folderHint.isNullOrEmpty()) {
                        Text(
                            text = folderHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_about, workload.subject.name))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (workload.subject.pinned) R.string.learning_subject_unpin else R.string.learning_subject_pin,
                                    ),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.learning_subject_move)) },
                            onClick = {
                                menuOpen = false
                                onMove()
                            },
                        )
                    }
                }
            }
            SubjectWorkloadLine(
                workload = workload,
                onPractice = onPractice,
                onSmallRound = onSmallRound,
                onPractiseMissed = onPractiseMissed,
            )
        }
    }
}

/**
 * Displays due and new Teilfragen separately with "Üben", optional "5 Teilfragen", and "Nicht gewusste üben (N)".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectWorkloadLine(
    workload: SubjectWorkload,
    onPractice: () -> Unit,
    onSmallRound: () -> Unit,
    onPractiseMissed: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            workload.totalCards == 0 -> Text(
                text = stringResource(R.string.learning_no_cards),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            workload.done -> {
                Text(
                    text = if (workload.waiting > 0) {
                        stringResource(R.string.learning_done_today_waiting, workload.waiting)
                    } else {
                        stringResource(R.string.learning_done_today)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (workload.missedOpenCount > 0) {
                    OutlinedButton(onClick = onPractiseMissed) {
                        Text(stringResource(R.string.learning_practise_missed, workload.missedOpenCount))
                    }
                }
            }
            else -> {
                val counts = buildList {
                    if (workload.dueCount > 0) add(stringResource(R.string.learning_due_count, workload.dueCount))
                    if (workload.newCount > 0) add(stringResource(R.string.learning_new_count, workload.newCount))
                    if (workload.waiting > 0) add(stringResource(R.string.learning_waiting, workload.waiting))
                }.joinToString(" · ")
                Text(
                    text = counts,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(onClick = onPractice) {
                        Text(stringResource(R.string.learning_practise))
                    }
                    if (workload.remaining.size > SMALL_ROUND_SIZE) {
                        OutlinedButton(onClick = onSmallRound) {
                            Text(stringResource(R.string.learning_small_round))
                        }
                    }
                }
            }
        }
        if (workload.isRestDay && workload.totalCards > 0) {
            Text(
                text = stringResource(R.string.learning_rest_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Dialog for creating or renaming a **Fach**. */
@Composable
internal fun SubjectNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> SubjectSaveResult,
    onSaved: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.learning_subject_name)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { err -> { Text(stringResource(err)) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        when (onConfirm(name)) {
                            is SubjectSaveResult.Saved -> onSaved()
                            SubjectSaveResult.Blank -> error = R.string.learning_subject_blank
                            SubjectSaveResult.Duplicate -> error = R.string.learning_subject_duplicate
                            SubjectSaveResult.TooLong -> error = R.string.learning_subject_too_long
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
