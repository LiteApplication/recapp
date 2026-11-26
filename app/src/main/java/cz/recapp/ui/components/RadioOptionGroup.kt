package cz.recapp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cz.recapp.ui.haptics.LocalHaptics

/** All the options of a setting shown at once as radio buttons; the whole row is tappable. */
@Composable
fun RadioOptionGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    supporting: List<String> = emptyList(), // optional second line per option
    enabled: Boolean = true,
    titleSuffix: @Composable (Int) -> Unit = {}, // shown right after the option label, e.g. a checkmark
    trailing: @Composable (Int) -> Unit = {}, // shown at the far right of the row, e.g. a button
) {
    val haptics = LocalHaptics.current
    Column(modifier.selectableGroup()) {
        options.forEachIndexed { index, label ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(selected = index == selectedIndex, enabled = enabled, onClick = {
                        if (index != selectedIndex) haptics.tick()
                        onSelect(index)
                    }, role = Role.RadioButton)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = index == selectedIndex, onClick = null, enabled = enabled)
                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.let { if (enabled) it else it.copy(alpha = 0.38f) },
                        )
                        titleSuffix(index)
                    }
                    supporting.getOrNull(index)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.let { c -> if (enabled) c else c.copy(alpha = 0.38f) },
                        )
                    }
                }
                trailing(index)
            }
        }
    }
}
