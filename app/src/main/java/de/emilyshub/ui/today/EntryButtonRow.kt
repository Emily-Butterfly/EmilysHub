package de.emilyshub.ui.today

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.emilyshub.Day
import de.emilyshub.R
import de.emilyshub.routines.OpensTracking
import de.emilyshub.today.EntryButton
import de.emilyshub.today.SavedEntries
import de.emilyshub.ui.rememberNow

/**
 * The entry Heute's big button opens now by [day]'s clock, with the entries [saved] through the app (#189), kept
 * current while Heute shows, so that it comes and goes as the time crosses a window's edge; none while it does not show.
 */
@Composable
fun rememberEntryButton(day: Day, saved: SavedEntries): OpensTracking? =
    EntryButton.at(rememberNow(day).atZone(day.zone()).toLocalDateTime(), saved)

/**
 * The big button at the top of Heute (SPEC.md §1, §17; #189): "Morgeneintrag" or "Abendeintrag", as [opens] has it,
 * over the whole width and filled, which opens that entry of Tracking ([onOpen]).
 */
@Composable
internal fun EntryButtonRow(opens: OpensTracking, onOpen: (OpensTracking) -> Unit) {
    val label = when (opens) {
        OpensTracking.Morning -> R.string.today_entry_morning
        OpensTracking.Evening -> R.string.today_entry_evening
    }
    Button(
        onClick = { onOpen(opens) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp)
            .heightIn(min = 64.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    }
}
