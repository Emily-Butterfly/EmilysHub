package de.emilyshub.ui.languages

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.emilyshub.R
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.ProgressFile
import de.emilyshub.languages.VocabFile
import de.emilyshub.ui.launchNow

/**
 * Writing the Lernstand of the language [languageId] into the Vokabeldatei at [source], picked in Android's file dialog
 * (SPEC.md §15, Abgleich; #173): a file not read, or with no vocable with a card, says so; else first that the new
 * Fassung is not encrypted and how many vocables get their Lernstand, then the save dialog with "vokabeln.json"
 * offered, the file picked staying as it is; what saving came to is told. [onDone] once it is over.
 */
@Composable
fun VocabProgressDialog(flashcards: Flashcards, languageId: Long, source: String, onDone: () -> Unit) {
    val progress by produceState<ProgressFile?>(null, flashcards, languageId, source) { value = flashcards.vocabProgress(languageId, source) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val written = progress as? ProgressFile.Written
        if (uri == null || written == null) {
            onDone()
        } else {
            scope.launchNow {
                tellSaved(context, flashcards.saveVocabProgress(uri.toString(), written), written.vocabs)
                onDone()
            }
        }
    }
    val title = @Composable { Text(stringResource(R.string.vocab_progress_write)) }
    when (val shown = progress) {
        null -> Unit
        is ProgressFile.Written -> AlertDialog(
            onDismissRequest = onDone,
            title = title,
            text = { Text(pluralStringResource(R.plurals.vocab_progress_hint, shown.vocabs, shown.vocabs)) },
            confirmButton = { TextButton(onClick = { save.launch(VOCAB_FILE_NAME) }) { Text(stringResource(R.string.vocab_progress_continue)) } },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
        )
        else -> AlertDialog(
            onDismissRequest = onDone,
            title = title,
            text = { Text(refusal(shown)) },
            confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** What the save dialog offers: the name the tutor gave the file. */
private const val VOCAB_FILE_NAME = "vokabeln.json"

/** Why nothing is written of [progress]. */
@Composable
private fun refusal(progress: ProgressFile): String = when (progress) {
    is ProgressFile.Refused -> when (progress.file) {
        VocabFile.TooLarge -> stringResource(R.string.vocab_file_too_large)
        VocabFile.TooMany -> stringResource(R.string.vocab_file_too_many)
        VocabFile.NotVocabFile -> stringResource(R.string.vocab_file_not_vocab_file)
        VocabFile.MissingInFolder -> stringResource(R.string.vocab_file_missing_in_folder)
        // A file read is never refused, but [ProgressFile.Empty].
        is VocabFile.Read -> stringResource(R.string.vocab_file_none)
    }
    ProgressFile.Empty -> stringResource(R.string.vocab_file_none)
    else -> stringResource(R.string.vocab_progress_none_with_card)
}

/** Says what saving the [vocabs] vocables' Lernstand came to, as [saved] says. */
private fun tellSaved(context: Context, saved: Boolean, vocabs: Int) {
    val text = if (saved) {
        context.resources.getQuantityString(R.plurals.vocab_progress_saved, vocabs, vocabs)
    } else {
        context.getString(R.string.vocab_progress_failed)
    }
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}
