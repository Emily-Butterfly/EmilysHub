package de.emilyshub.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.routines.Energy

/**
 * "Energie-Budget pro Tag" (SPEC.md §1; #183): off, or what a day may ask of energy, 1 to 30, for Heute to name beside
 * what it asks ("Energie heute: 7 von 10"). Turned on, it starts at [START]; [onChange] gets none for off.
 */
@Composable
internal fun EnergyBudgetSetting(budget: Int?, onChange: (Int?) -> Unit) {
    val budgets = Energy.BUDGETS
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = budget != null, role = Role.Switch, onValueChange = { on -> onChange(if (on) START else null) })
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.energy_budget_title), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(if (budget == null) R.string.energy_budget_off else R.string.energy_budget_on),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = budget != null, onCheckedChange = null, modifier = Modifier.padding(start = 16.dp))
        }
        budget ?: return@Column
        Stepper(
            value = stringResource(R.string.energy_budget_value, budget),
            onLess = { onChange(budget - 1) }.takeIf { budget > budgets.first },
            onMore = { onChange(budget + 1) }.takeIf { budget < budgets.last },
            lessLabel = R.string.energy_budget_less,
            moreLabel = R.string.energy_budget_more,
        )
    }
}

/** The budget a day starts with once turned on. */
private const val START = 10
