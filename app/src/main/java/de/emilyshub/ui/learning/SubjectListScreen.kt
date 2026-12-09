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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import de.emilyshub.R
import de.emilyshub.learning.Learning
import de.emilyshub.learning.Subject
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace

/**
 * Manages all **Fächer** in **Lernen** (active and archived): create, rename, pin, move to folder,
 * archive/unarchive, and delete (directly when empty, or after explicit confirmation when non-empty).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectListScreen(
    learning: Learning,
    onOpenSubject: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val subjects by remember(learning) { learning.observeSubjects() }.collectAsState(initial = null)
    val folders by remember(learning) { learning.observeFolders() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var createOpen by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Subject?>(null) }
    var moving by remember { mutableStateOf<Subject?>(null) }
    var confirmDelete by remember { mutableStateOf<Pair<Subject, Int>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learning_subjects_manage)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.learning_subject_create))
            }
        },
    ) { padding ->
        val list = subjects
        when {
            list == null -> Unit
            list.isEmpty() -> PlaceholderScreen(stringResource(R.string.learning_empty), padding)
            else -> {
                val active = list.filter { !it.archived }
                val archived = list.filter { it.archived }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(16.dp).plusFabSpace(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (active.isNotEmpty()) {
                        item(key = "active-header") {
                            Text(
                                text = stringResource(R.string.learning_subject_active_section),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        items(active, key = { it.id }) { subject ->
                            SubjectRow(
                                subject = subject,
                                folderLabel = subject.folderId?.let { folderPathLabel(folders, it) }.orEmpty(),
                                onOpen = { onOpenSubject(subject.id) },
                                onTogglePin = { scope.launchNow { learning.setSubjectPinned(subject.id, !subject.pinned) } },
                                onMove = { moving = subject },
                                onRename = { renaming = subject },
                                onToggleArchive = { scope.launchNow { learning.setSubjectArchived(subject.id, true) } },
                                onDelete = {
                                    scope.launchNow {
                                        val count = learning.cardCount(subject.id)
                                        if (count == 0) {
                                            learning.deleteSubject(subject.id)
                                        } else {
                                            confirmDelete = subject to count
                                        }
                                    }
                                },
                            )
                        }
                    }
                    if (archived.isNotEmpty()) {
                        item(key = "archived-header") {
                            Text(
                                text = stringResource(R.string.learning_subject_archived_section),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .semantics { heading() },
                            )
                        }
                        items(archived, key = { it.id }) { subject ->
                            SubjectRow(
                                subject = subject,
                                folderLabel = subject.folderId?.let { folderPathLabel(folders, it) }.orEmpty(),
                                onOpen = { onOpenSubject(subject.id) },
                                onTogglePin = { scope.launchNow { learning.setSubjectPinned(subject.id, !subject.pinned) } },
                                onMove = { moving = subject },
                                onRename = { renaming = subject },
                                onToggleArchive = { scope.launchNow { learning.setSubjectArchived(subject.id, false) } },
                                onDelete = {
                                    scope.launchNow {
                                        val count = learning.cardCount(subject.id)
                                        if (count == 0) {
                                            learning.deleteSubject(subject.id)
                                        } else {
                                            confirmDelete = subject to count
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (createOpen) {
        SubjectNameDialog(
            title = stringResource(R.string.learning_subject_create),
            initialName = "",
            onDismiss = { createOpen = false },
            onConfirm = { learning.createSubject(it) },
            onSaved = { createOpen = false },
        )
    }

    renaming?.let { target ->
        SubjectNameDialog(
            title = stringResource(R.string.learning_subject_rename),
            initialName = target.name,
            onDismiss = { renaming = null },
            onConfirm = { learning.renameSubject(target.id, it) },
            onSaved = { renaming = null },
        )
    }

    moving?.let { target ->
        ChooseFolderDialog(
            title = stringResource(R.string.learning_subject_move),
            folders = folders,
            currentFolderId = target.folderId,
            onDismiss = { moving = null },
            onConfirm = { newFolderId ->
                moving = null
                scope.launchNow { learning.setSubjectFolder(target.id, newFolderId) }
            },
        )
    }

    confirmDelete?.let { (subject, count) ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.learning_subject_delete_confirm_title, subject.name)) },
            text = { Text(stringResource(R.string.learning_subject_delete_confirm_body, count)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = null
                        scope.launchNow { learning.deleteSubject(subject.id) }
                    },
                ) {
                    Text(stringResource(R.string.learning_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text(stringResource(R.string.learning_cancel))
                }
            },
        )
    }
}

@Composable
private fun SubjectRow(
    subject: Subject,
    folderLabel: String,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onToggleArchive: () -> Unit,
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
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (subject.pinned) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.learning_pinned_section),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (folderLabel.isNotEmpty()) {
                    Text(
                        text = folderLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_about, subject.name))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (!subject.archived) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (subject.pinned) R.string.learning_subject_unpin else R.string.learning_subject_pin,
                                    ),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onTogglePin()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_subject_move)) },
                        onClick = {
                            menuOpen = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_subject_rename)) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (subject.archived) {
                                        R.string.learning_subject_unarchive
                                    } else {
                                        R.string.learning_subject_archive
                                    },
                                ),
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onToggleArchive()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.learning_subject_delete)) },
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
