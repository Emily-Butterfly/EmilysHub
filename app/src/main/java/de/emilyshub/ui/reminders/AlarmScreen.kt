package de.emilyshub.ui.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.reminders.PutOffChoice
import de.emilyshub.reminders.ReminderFace
import de.emilyshub.reminders.putOffLabel

/** What the full-screen alarm shows of what it rings for, a routine or a to-do, as its notification does ([face]); [key] tells them apart. */
data class AlarmShown(val key: String, val face: ReminderFace)

/**
 * The full-screen alarm (SPEC.md §3, §5, §9). While [locked], it only says "Erinnerung fällig", or the name and time
 * of one that allows them there, and offers to unlock or close; once unlocked, it shows what it rings for, [shown],
 * with "Erledigt · Später", and "Überspringen · Heute nicht" for a routine; for coupled routines due together, a
 * "done" for each of them ([onDoneOf]) instead of "Erledigt", the rest for all of them; after "Später" the choice
 * when to come back, out of [putOffChoices]; without any, there is no "Später". A routine with a checklist offers
 * "Starten" too ([onStart], #103), and one that opens an entry of Tracking "Eintragen" ([onTrack], #169), never a joint
 * alarm.
 */
@Composable
fun AlarmScreen(
    shown: AlarmShown?,
    putOffChoices: List<PutOffChoice>,
    locked: Boolean,
    onUnlock: () -> Unit,
    onDone: () -> Unit,
    onDoneOf: (Long) -> Unit,
    onPutOff: (PutOffChoice) -> Unit,
    onSkip: () -> Unit,
    onDrop: () -> Unit,
    onClose: () -> Unit,
    onStart: () -> Unit,
    onTrack: () -> Unit = {},
) {
    // For the reminder shown: another one coming first starts with its actions again.
    var choosingPutOff by rememberSaveable(shown?.key) { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                locked -> {
                    val onLockScreen = shown?.face?.onLockScreen
                    if (onLockScreen != null) {
                        Title(onLockScreen.title)
                        onLockScreen.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
                    } else {
                        Title(stringResource(R.string.reminder_public))
                    }
                    WideButton(stringResource(R.string.alarm_unlock), onUnlock, primary = true)
                    TextButton(onClick = onClose) { Text(stringResource(R.string.alarm_close)) }
                }
                // Only for a moment, until the reminder is read.
                shown == null -> Unit
                choosingPutOff -> {
                    Title(shown.face.title)
                    Text(stringResource(R.string.reminder_put_off_when), style = MaterialTheme.typography.bodyLarge)
                    val context = LocalContext.current
                    putOffChoices.forEach { choice ->
                        WideButton(context.putOffLabel(choice), onClick = { onPutOff(choice) })
                    }
                    TextButton(onClick = { choosingPutOff = false }) { Text(stringResource(R.string.cancel)) }
                }
                else -> {
                    Title(shown.face.title)
                    shown.face.text?.let { Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
                    if (shown.face.startable) WideButton(stringResource(R.string.run_start), onStart, primary = true)
                    // The entry of Tracking the routine opens (#169); only once unlocked, never naming Tracking.
                    if (shown.face.tracks) WideButton(stringResource(R.string.today_track), onTrack, primary = true)
                    if (shown.face.each.isEmpty()) {
                        WideButton(stringResource(R.string.reminder_done), onDone, primary = true)
                    } else {
                        shown.face.each.forEach { choice ->
                            WideButton(stringResource(R.string.alarm_done_of, choice.name), { onDoneOf(choice.id) }, primary = true)
                        }
                    }
                    if (putOffChoices.isNotEmpty()) {
                        WideButton(stringResource(R.string.reminder_put_off), onClick = { choosingPutOff = true })
                    }
                    if (shown.face.skippable) {
                        TextButton(onClick = onSkip) { Text(stringResource(R.string.reminder_skip)) }
                        TextButton(onClick = onDrop) { Text(stringResource(R.string.reminder_drop)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun WideButton(label: String, onClick: () -> Unit, primary: Boolean = false) {
    val modifier = Modifier.fillMaxWidth()
    if (primary) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}
