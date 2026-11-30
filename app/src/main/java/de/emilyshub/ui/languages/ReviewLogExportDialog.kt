package de.emilyshub.ui.languages

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.emilyshub.R
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.ReviewLogSaving
import de.emilyshub.ui.launchNow
import java.time.LocalDate

/**
 * Exporting the Protokoll of the language [languageId] (SPEC.md §15; #178): with no answer yet, it says so; else first
 * that the file is not encrypted and holds only the answers to the language's cards, without their texts, then the
 * save dialog with "Protokoll Arabisch 2026-11-30.json" offered; what it came to is told. [onDone] once it is over.
 */
@Composable
fun ReviewLogExportDialog(flashcards: Flashcards, languageId: Long, today: LocalDate, onDone: () -> Unit) {
    val any by produceState<Boolean?>(null, flashcards, languageId) { value = flashcards.hasReviews(languageId) }
    val name by remember(flashcards, languageId) { flashcards.languageName(languageId) }.collectAsState(initial = "")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) {
            onDone()
        } else {
            scope.launchNow {
                tellSaved(context, flashcards.exportReviews(languageId, uri.toString()))
                onDone()
            }
        }
    }
    when (any) {
        null -> Unit
        false -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(R.string.review_log_export)) },
            text = { Text(stringResource(R.string.review_log_export_empty)) },
            confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.ok)) } },
        )
        true -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(R.string.review_log_export)) },
            text = { Text(stringResource(R.string.review_log_export_hint)) },
            confirmButton = {
                TextButton(onClick = { save.launch(reviewLogFileName(name, today)) }) { Text(stringResource(R.string.review_log_export_continue)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** "Protokoll Arabisch 2026-11-30.json": what the save dialog offers. */
internal fun reviewLogFileName(language: String, today: LocalDate): String =
    "Protokoll ${language.ifBlank { "Sprache" }} $today.json".replace(Regex("""[\\/:*?"<>|]"""), "-")

/** Says what saving came to. */
private fun tellSaved(context: Context, saving: ReviewLogSaving) {
    val text = when (saving) {
        is ReviewLogSaving.Saved -> context.resources.getQuantityString(R.plurals.review_log_export_saved, saving.answers, saving.answers)
        ReviewLogSaving.Empty -> context.getString(R.string.review_log_export_empty)
        ReviewLogSaving.Failed -> context.getString(R.string.review_log_export_failed)
    }
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}
