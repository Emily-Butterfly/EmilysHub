package de.emilyshub.ui.learning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.CardSaveResult
import de.emilyshub.learning.ClozeText
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningCardDraft
import de.emilyshub.learning.LearningImageImportResult
import de.emilyshub.learning.LearningImageStorage
import de.emilyshub.learning.OcclusionGeometry
import de.emilyshub.ui.launchNow
import java.io.Serializable

/** What the Lernen card editor opens on: a new card in a subject (optionally in a topic) or an existing card. */
sealed interface LearningCardEditorTarget : Serializable {
    data class New(
        val subjectId: Long,
        val topicId: Long? = null,
        val initialText: String = "",
        val initialSource: String = "",
    ) : LearningCardEditorTarget

    data class Edit(val cardId: Long) : LearningCardEditorTarget
}

/**
 * Editor for a Lückentext or image-occlusion card in **Lernen** (#197, #214): supports multi-cloze text
 * (up to 10 000 chars), optional **Lernbild** with finger-drawn relative occlusion rectangles (0..1),
 * optional topic, note, Quelle, Stand, non-blocking duplicate text hint, "Speichern", and "Speichern und neue".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearningCardEditorScreen(
    learning: Learning,
    target: LearningCardEditorTarget,
    onClose: () -> Unit,
) {
    var subjectId by rememberSaveable(target) {
        mutableStateOf((target as? LearningCardEditorTarget.New)?.subjectId)
    }
    var topicId by rememberSaveable(target) {
        mutableStateOf((target as? LearningCardEditorTarget.New)?.topicId)
    }
    var text by rememberSaveable(target) {
        mutableStateOf((target as? LearningCardEditorTarget.New)?.initialText.orEmpty())
    }
    var note by rememberSaveable(target) { mutableStateOf("") }
    var source by rememberSaveable(target) {
        mutableStateOf((target as? LearningCardEditorTarget.New)?.initialSource.orEmpty())
    }
    var edition by rememberSaveable(target) { mutableStateOf("") }
    var selectedKeywordIds by rememberSaveable(target) { mutableStateOf(emptySet<Long>()) }
    var imageId by rememberSaveable(target) { mutableStateOf<Long?>(null) }
    var occlusionJson by rememberSaveable(target) { mutableStateOf("") }
    var imageMessage by remember { mutableStateOf<Int?>(null) }
    var imageMessageIsError by remember { mutableStateOf(false) }
    var loaded by rememberSaveable(target) { mutableStateOf(target is LearningCardEditorTarget.New) }
    var error by remember { mutableStateOf<Int?>(null) }
    var duplicateHint by remember { mutableStateOf(false) }
    var topicMenuOpen by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val occlusions = remember(occlusionJson) { OcclusionGeometry.decode(occlusionJson) }
    val imageStorage by remember(learning) { learning.observeImageStorage() }
        .collectAsState(initial = LearningImageStorage(count = 0, totalBytes = 0L))

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launchNow {
                when (val result = learning.importLearningImage(uri.toString())) {
                    is LearningImageImportResult.Imported -> {
                        imageId = result.image.id
                        imageMessageIsError = false
                        imageMessage = if (result.deduplicated) R.string.learning_image_deduplicated else null
                        error = null
                    }
                    LearningImageImportResult.Unreadable -> {
                        imageMessageIsError = true
                        imageMessage = R.string.learning_image_error_unreadable
                    }
                    LearningImageImportResult.PixelBomb -> {
                        imageMessageIsError = true
                        imageMessage = R.string.learning_image_error_pixel_bomb
                    }
                    LearningImageImportResult.TooLarge -> {
                        imageMessageIsError = true
                        imageMessage = R.string.learning_image_error_too_large
                    }
                    LearningImageImportResult.CountLimitReached -> {
                        imageMessageIsError = true
                        imageMessage = R.string.learning_image_error_count_limit
                    }
                    LearningImageImportResult.StorageLimitReached -> {
                        imageMessageIsError = true
                        imageMessage = R.string.learning_image_error_storage_limit
                    }
                }
            }
        }
    }

    LaunchedEffect(target) {
        if (target is LearningCardEditorTarget.Edit && !loaded) {
            val existing = learning.card(target.cardId)
            if (existing == null) {
                onClose()
                return@LaunchedEffect
            }
            subjectId = existing.subjectId
            topicId = existing.topicId
            text = existing.text
            note = existing.note
            source = existing.source
            edition = existing.edition
            imageId = existing.imageId
            occlusionJson = existing.occlusionJson.orEmpty()
            selectedKeywordIds = learning.cardKeywordIds(target.cardId)
            loaded = true
        }
    }

    val currentSubjectId = subjectId
    val topics by remember(learning, currentSubjectId) {
        if (currentSubjectId != null) learning.observeTopics(currentSubjectId) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val keywords by remember(learning) { learning.observeKeywords() }.collectAsState(initial = emptyList())

    val parsed = remember(text) { ClozeText.parse(text) }
    val detectedSubquestionCount = if (imageId != null && occlusions.isNotEmpty()) {
        OcclusionGeometry.groups(occlusions).size
    } else {
        parsed.groups.size
    }

    LaunchedEffect(currentSubjectId, text) {
        duplicateHint = if (currentSubjectId != null && parsed.groups.isNotEmpty()) {
            learning.hasDuplicateText(
                subjectId = currentSubjectId,
                text = text,
                excludeCardId = (target as? LearningCardEditorTarget.Edit)?.cardId,
            )
        } else {
            false
        }
    }

    fun save(andNew: Boolean) {
        val sid = subjectId ?: return
        scope.launchNow {
            val result = learning.saveCard(
                cardId = (target as? LearningCardEditorTarget.Edit)?.cardId,
                draft = LearningCardDraft(
                    subjectId = sid,
                    topicId = topicId,
                    text = text,
                    note = note,
                    source = source,
                    edition = edition,
                    keywordIds = selectedKeywordIds,
                    imageId = imageId,
                    occlusions = occlusions,
                ),
            )
            when (result) {
                is CardSaveResult.Saved -> {
                    if (andNew) {
                        text = ""
                        note = ""
                        imageId = null
                        occlusionJson = ""
                        imageMessage = null
                        error = null
                        duplicateHint = false
                    } else {
                        onClose()
                    }
                }
                CardSaveResult.NoCloze,
                CardSaveResult.TooFewSteps,
                -> error = R.string.learning_card_no_cloze
                CardSaveResult.TextTooLong,
                CardSaveResult.NoteTooLong,
                CardSaveResult.SourceTooLong,
                CardSaveResult.EditionTooLong,
                -> error = R.string.learning_card_too_long
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (target is LearningCardEditorTarget.New) R.string.learning_card_create else R.string.learning_card_edit,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    if (target is LearningCardEditorTarget.Edit) {
                        IconButton(onClick = { deleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.learning_card_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = { Text(stringResource(R.string.learning_card_text_label)) },
                minLines = 3,
                isError = error != null,
                supportingText = {
                    when {
                        error != null -> Text(stringResource(error!!))
                        detectedSubquestionCount == 1 -> Text(stringResource(R.string.learning_card_one_subquestion_detected))
                        detectedSubquestionCount > 1 -> Text(stringResource(R.string.learning_card_subquestions_detected, detectedSubquestionCount))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = {
                    val next = ClozeText.nextClozeNumber(text)
                    val prefix = if (text.isEmpty() || text.endsWith(" ") || text.endsWith("\n")) "" else " "
                    text = "$text$prefix{{c$next::}}"
                },
            ) {
                Text(stringResource(R.string.learning_card_insert_cloze))
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.learning_image_section_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    LearningImageStorageBanner(storage = imageStorage)
                    OutlinedButton(
                        onClick = { imagePicker.launch(arrayOf("image/*")) },
                        enabled = imageStorage.canAddMore || imageId != null,
                    ) {
                        Text(stringResource(R.string.learning_image_pick))
                    }
                    imageMessage?.let { msgRes ->
                        Text(
                            text = stringResource(msgRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (imageMessageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val currentImageId = imageId
                    if (currentImageId != null) {
                        LearningImageOcclusionEditor(
                            learning = learning,
                            imageId = currentImageId,
                            rects = occlusions,
                            onRectsChange = { updated ->
                                occlusionJson = OcclusionGeometry.encode(updated)
                                error = null
                            },
                            onRemoveImage = {
                                imageId = null
                                occlusionJson = ""
                                imageMessage = null
                            },
                        )
                    }
                }
            }

            if (duplicateHint) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.learning_card_duplicate_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (topics.isNotEmpty()) {
                val selectedTopicName = topics.firstOrNull { it.topic.id == topicId }?.topic?.name
                    ?: stringResource(R.string.learning_topic_none)
                Box {
                    OutlinedButton(onClick = { topicMenuOpen = true }) {
                        Text("${stringResource(R.string.learning_card_topic_label)}: $selectedTopicName")
                    }
                    DropdownMenu(expanded = topicMenuOpen, onDismissRequest = { topicMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.learning_topic_none)) },
                            onClick = {
                                topicId = null
                                topicMenuOpen = false
                            },
                        )
                        topics.forEach { summary ->
                            DropdownMenuItem(
                                text = { Text(summary.topic.name) },
                                onClick = {
                                    topicId = summary.topic.id
                                    topicMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.learning_card_note_label)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = source,
                onValueChange = { source = it },
                label = { Text(stringResource(R.string.learning_card_source_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = edition,
                onValueChange = { edition = it },
                label = { Text(stringResource(R.string.learning_card_edition_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            KeywordPickerSection(
                keywords = keywords,
                selectedIds = selectedKeywordIds,
                onToggle = { id ->
                    selectedKeywordIds = if (id in selectedKeywordIds) selectedKeywordIds - id else selectedKeywordIds + id
                },
                onCreateKeyword = { learning.createKeyword(it) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { save(andNew = false) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.learning_card_save))
                }
                if (target is LearningCardEditorTarget.New) {
                    OutlinedButton(
                        onClick = { save(andNew = true) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.learning_card_save_and_new))
                    }
                }
            }
        }
    }

    if (deleteConfirm && target is LearningCardEditorTarget.Edit) {
        AlertDialog(
            onDismissRequest = { deleteConfirm = false },
            title = { Text(stringResource(R.string.learning_card_delete_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirm = false
                        scope.launchNow {
                            learning.deleteCard(target.cardId)
                            onClose()
                        }
                    },
                ) {
                    Text(stringResource(R.string.learning_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = false }) {
                    Text(stringResource(R.string.learning_cancel))
                }
            },
        )
    }
}
