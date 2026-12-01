package de.emilyshub.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.todos.DueTodo

/**
 * The Schontag of yesterday in its header (SPEC.md §1, Gestern nachtragen; #168): "Schontag" to make it one ([onRest]);
 * once it is one, what that means, and "Zurücknehmen" ([onUnrest]).
 */
@Composable
internal fun RestDayLine(restDay: Boolean, onRest: () -> Unit, onUnrest: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (restDay) {
            Text(
                text = stringResource(R.string.rest_day_is),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        RestDayButton(restDay, onRest, onUnrest)
    }
}

/** "Schontag" to make the day one ([onRest], #168), or on one, "Zurücknehmen" ([onUnrest]). */
@Composable
internal fun RestDayButton(restDay: Boolean, onRest: () -> Unit, onUnrest: () -> Unit) {
    if (restDay) {
        TextButton(onClick = onUnrest) { Text(stringResource(R.string.rest_day_undo)) }
    } else {
        TextButton(onClick = onRest) { Text(stringResource(R.string.rest_day)) }
    }
}

/**
 * Asks which of today's [todos] go to tomorrow, as the day became a Schontag (#168): each to tick, none ticked at
 * first, each with its energy if it has one ("Rezept abholen · mittel", #184), in the order given; [onMove] those
 * ticked, the rest staying, or [onKeep] all.
 */
@Composable
internal fun RestDayTodosDialog(todos: List<DueTodo>, onMove: (List<DueTodo>) -> Unit, onKeep: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.rest_day_todos_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.rest_day_todos_text), modifier = Modifier.padding(bottom = 8.dp))
                todos.forEach { todo ->
                    val ticked = todo.todoId in chosen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = ticked,
                                role = Role.Checkbox,
                                onValueChange = { chosen = if (it) chosen + todo.todoId else chosen - todo.todoId },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = ticked, onCheckedChange = null)
                        Text(withEnergy(todo.title, todo.energy), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onMove(todos.filter { it.todoId in chosen }) }, enabled = chosen.isNotEmpty()) {
                Text(stringResource(R.string.rest_day_todos_move))
            }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.rest_day_todos_keep)) } },
    )
}
