package de.emilyshub.ui.languages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.languages.Card

/**
 * The Wortfamilie of a card in its editor (SPEC.md §15; #172): "Gleiche Wurzel:" and the fronts of [family], each
 * opening its card when tapped ([onOpen]); nothing for none.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RootFamilyLine(family: List<Card>, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    if (family.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.card_root_family_label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        family.forEachIndexed { index, card ->
            if (index > 0) Text("·", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.CenterVertically))
            Text(
                card.front,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(role = Role.Button) { onOpen(card.id) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}
