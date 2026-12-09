package de.emilyshub.ui.learning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.data.InputText
import de.emilyshub.learning.FolderSaveResult
import de.emilyshub.learning.SubjectFolder
import de.emilyshub.ui.launchNow

/** Builds the path from root to [folderId] (e.g. `["Klinik", "Chirurgie"]`), safe against malformed cycles. */
internal fun folderPath(folders: List<SubjectFolder>, folderId: Long?): List<SubjectFolder> {
    if (folderId == null) return emptyList()
    val byId = folders.associateBy { it.id }
    val chain = mutableListOf<SubjectFolder>()
    val visited = mutableSetOf<Long>()
    var cursor: Long? = folderId
    while (cursor != null && visited.add(cursor)) {
        val f = byId[cursor] ?: break
        chain += f
        cursor = f.parentId
    }
    return chain.asReversed()
}

/** Returns all descendant folder IDs of [folderId] (including [folderId] itself), for cycle-free move targets. */
internal fun folderSubtreeIds(folders: List<SubjectFolder>, folderId: Long): Set<Long> {
    val children = folders.groupBy { it.parentId }
    val result = mutableSetOf<Long>()
    val queue = ArrayDeque<Long>()
    queue.add(folderId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        if (result.add(current)) {
            children[current].orEmpty().forEach { queue.add(it.id) }
        }
    }
    return result
}

/** Formats a folder's full path (`"Klinik / Chirurgie"`) for display in pickers and subtitles. */
internal fun folderPathLabel(folders: List<SubjectFolder>, folderId: Long?): String =
    folderPath(folders, folderId).joinToString(" / ") { it.name }

/** Dialog to create or rename a [SubjectFolder] (#216). */
@Composable
internal fun FolderNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> FolderSaveResult,
    onSaved: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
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
                    label = { Text(stringResource(R.string.learning_folder_name)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(stringResource(it)) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launchNow {
                        when (onConfirm(name)) {
                            is FolderSaveResult.Saved -> onSaved()
                            FolderSaveResult.Blank -> error = R.string.learning_folder_blank
                            FolderSaveResult.TooLong -> error = R.string.learning_folder_too_long
                            FolderSaveResult.Duplicate -> error = R.string.learning_folder_duplicate
                            FolderSaveResult.Cycle -> error = R.string.learning_folder_cycle
                        }
                    }
                },
            ) { Text(stringResource(R.string.learning_card_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.learning_cancel)) }
        },
    )
}

/** Dialog to pick a target [SubjectFolder] (or root `null`) for moving a subject or folder (#216). */
@Composable
internal fun ChooseFolderDialog(
    title: String,
    folders: List<SubjectFolder>,
    currentFolderId: Long?,
    excludedFolderIds: Set<Long> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    var selected by remember(currentFolderId) { mutableStateOf(currentFolderId) }
    val options = remember(folders, excludedFolderIds) {
        folders
            .filter { it.id !in excludedFolderIds }
            .map { it to folderPathLabel(folders, it.id) }
            .sortedWith(compareBy(InputText.byName) { it.second })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { selected = null },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected == null, onClick = { selected = null })
                    Text(
                        text = stringResource(R.string.learning_folder_root),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                options.forEach { (folder, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { selected = folder.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == folder.id, onClick = { selected = folder.id })
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) {
                Text(stringResource(R.string.learning_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.learning_cancel)) }
        },
    )
}
