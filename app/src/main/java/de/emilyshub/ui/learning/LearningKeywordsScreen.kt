package de.emilyshub.ui.learning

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.KeywordSaveResult
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningKeyword
import de.emilyshub.ui.PlaceholderScreen
import de.emilyshub.ui.launchNow
import de.emilyshub.ui.plusFabSpace

/**
 * Management screen for cross-subject **Schlagwörter** in **Lernen** (#198):
 * strictly separate from the everyday tags of Routinen, To-dos, Zielen, and Notizen (ADR 0001, ADR 0005).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearningKeywordsScreen(
    learning: Learning,
    onPractiseKeyword: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val keywords by remember(learning) { learning.observeKeywords() }.collectAsState(initial = emptyList())
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var createOpen by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<LearningKeyword?>(null) }
    var deleting by remember { mutableStateOf<LearningKeyword?>(null) }
    val scope = rememberCoroutineScope()

    val filteredKeywords = remember(keywords, searchQuery) {
        val needle = de.emilyshub.data.InputText.searchable(searchQuery)
        if (needle.isEmpty()) keywords else keywords.filter { de.emilyshub.data.InputText.searchable(it.name).contains(needle) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learning_keywords_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.learning_keyword_create))
            }
        },
    ) { padding ->
        if (keywords.isEmpty()) {
            PlaceholderScreen(stringResource(R.string.learning_keywords_empty), padding)
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp).plusFabSpace(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "keyword_search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(stringResource(R.string.learning_keywords_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (filteredKeywords.isEmpty()) {
                    item(key = "keyword_search_empty") {
                        Text(
                            text = stringResource(R.string.learning_keywords_search_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(filteredKeywords, key = { it.id }) { keyword ->
                    var menuOpen by remember { mutableStateOf(false) }
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = keyword.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = stringResource(R.string.more_about, keyword.name),
                                        )
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.learning_keyword_rename)) },
                                            onClick = {
                                                menuOpen = false
                                                renaming = keyword
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.learning_keyword_delete)) },
                                            onClick = {
                                                menuOpen = false
                                                deleting = keyword
                                            },
                                        )
                                    }
                                }
                            }
                            OutlinedButton(onClick = { onPractiseKeyword(keyword.id) }) {
                                Text(stringResource(R.string.learning_keyword_practise))
                            }
                        }
                    }
                }
            }
        }
    }

    if (createOpen) {
        KeywordNameDialog(
            title = stringResource(R.string.learning_keyword_create),
            initialName = "",
            onDismiss = { createOpen = false },
            onConfirm = { learning.createKeyword(it) },
            onSaved = { createOpen = false },
        )
    }

    renaming?.let { kw ->
        KeywordNameDialog(
            title = stringResource(R.string.learning_keyword_rename),
            initialName = kw.name,
            onDismiss = { renaming = null },
            onConfirm = { learning.renameKeyword(kw.id, it) },
            onSaved = { renaming = null },
        )
    }

    deleting?.let { kw ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.learning_keyword_delete)) },
            text = { Text(stringResource(R.string.learning_keyword_delete_body, kw.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        scope.launchNow { learning.deleteKeyword(kw.id) }
                    },
                ) {
                    Text(stringResource(R.string.learning_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.learning_cancel))
                }
            },
        )
    }
}

/** Multi-select **Schlagwörter** chip picker with inline "+ Neues Schlagwort" creation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeywordPickerSection(
    keywords: List<LearningKeyword>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
    onCreateKeyword: suspend (String) -> KeywordSaveResult,
) {
    var createOpen by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.learning_keywords_title),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            keywords.forEach { kw ->
                FilterChip(
                    selected = kw.id in selectedIds,
                    onClick = { onToggle(kw.id) },
                    label = { Text(kw.name) },
                )
            }
            OutlinedButton(onClick = { createOpen = true }) {
                Text(stringResource(R.string.learning_keyword_create))
            }
        }
    }

    if (createOpen) {
        KeywordNameDialog(
            title = stringResource(R.string.learning_keyword_create),
            initialName = "",
            onDismiss = { createOpen = false },
            onConfirm = onCreateKeyword,
            onSaved = { id ->
                createOpen = false
                if (id !in selectedIds) onToggle(id)
            },
        )
    }
}

/** Dialog for creating or renaming a **Schlagwort** in **Lernen**. */
@Composable
internal fun KeywordNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> KeywordSaveResult,
    onSaved: (Long) -> Unit,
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
                label = { Text(stringResource(R.string.learning_keyword_name)) },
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
                        when (val result = onConfirm(name)) {
                            is KeywordSaveResult.Saved -> onSaved(result.id)
                            KeywordSaveResult.Blank -> error = R.string.learning_keyword_blank
                            KeywordSaveResult.Duplicate -> error = R.string.learning_keyword_duplicate
                            KeywordSaveResult.TooLong -> error = R.string.learning_keyword_too_long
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
