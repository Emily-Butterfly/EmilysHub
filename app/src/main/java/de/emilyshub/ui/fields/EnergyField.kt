package de.emilyshub.ui.fields

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.emilyshub.R
import de.emilyshub.routines.Energy
import de.emilyshub.ui.SectionTitle

/** "Energie" of a routine or to-do (SPEC.md §2, §5; #183): keine, leicht, mittel or schwer; none until chosen. */
@Composable
fun EnergyField(energy: Energy?, onChange: (Energy?) -> Unit) {
    val choices = listOf(null) + Energy.entries
    Column {
        SectionTitle(stringResource(R.string.field_energy))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = energy == choice,
                    onClick = { onChange(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                    label = { Text(stringResource(choice?.choiceLabel ?: R.string.energy_none)) },
                )
            }
        }
    }
}

/** "Energie: mittel", for the row of "Mehr Optionen"; none without an energy. */
@Composable
fun energyOption(energy: Energy?): String? = energy?.let { stringResource(R.string.option_energy, stringResource(it.note)) }

/** How an entry on Heute names its energy in its small line: "leicht", "mittel" or "schwer" (SPEC.md §1; #183). */
val Energy.note: Int
    @StringRes get() = names.note

private val Energy.choiceLabel: Int
    @StringRes get() = names.choice

/** The names of an energy (SPEC.md §1, §2; #183): as a [choice] in the editors, "Leicht", and as a [note] on Heute, "leicht". */
private class EnergyNames(@StringRes val choice: Int, @StringRes val note: Int)

private val Energy.names: EnergyNames
    get() = when (this) {
        Energy.Light -> EnergyNames(R.string.energy_light, R.string.energy_light_note)
        Energy.Medium -> EnergyNames(R.string.energy_medium, R.string.energy_medium_note)
        Energy.Heavy -> EnergyNames(R.string.energy_heavy, R.string.energy_heavy_note)
    }
