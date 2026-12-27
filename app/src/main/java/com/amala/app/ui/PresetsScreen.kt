package com.amala.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.data.CustomPreset
import com.amala.app.model.Preset
import com.amala.app.viewmodel.MainViewModel

private val FEATURED_PRESETS = listOf(
    Preset.DEEP_BASS, Preset.ROCK, Preset.POP, Preset.CLASSICAL,
    Preset.JAZZ, Preset.VOCAL, Preset.EDM, Preset.GAMING, Preset.MOVIE,
)

/** Built-in signature presets plus permanent create/edit/rename/delete custom presets. */
@Composable
fun PresetsScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var nameDialog by remember { mutableStateOf<Pair<String, String?>?>(null) } // (initial, editingId)
    var typedName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<CustomPreset?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("EQ presets", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Active: ${ui.activeProfileName.ifBlank { ui.profile.preset.label }} · " +
                "presets are applied to the connected device and saved locally.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Signature presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ChipsGrid(FEATURED_PRESETS, ui.profile.preset, onSelect = viewModel::setPreset)
                Spacer(Modifier.height(10.dp))
                Text("More built-in", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ChipsGrid(Preset.entries.filterNot { it in FEATURED_PRESETS }, ui.profile.preset, onSelect = viewModel::setPreset)
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("My presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Save the current EQ curve as a named preset; edit, rename or delete anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        typedName = "My EQ ${ui.customPresets.size + 1}"
                        nameDialog = typedName to null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save current curve as new preset")
                }
                if (ui.customPresets.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("No custom presets yet.", style = MaterialTheme.typography.bodySmall)
                }
                ui.customPresets.forEach { preset ->
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            preset.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { viewModel.applyCustomPreset(preset.id) }) { Text("Apply") }
                        TextButton(onClick = {
                            typedName = preset.name
                            nameDialog = preset.name to preset.id
                        }) { Text("Rename") }
                        TextButton(onClick = {
                            // Update with current sliders when applying/overwriting via Edit
                            viewModel.overwriteCustomPreset(preset.id)
                        }) { Text("Update") }
                        TextButton(onClick = { confirmDelete = preset }) { Text("Delete") }
                    }
                }
            }
        }
    }

    nameDialog?.let { (initial, editingId) ->
        AlertDialog(
            onDismissRequest = { nameDialog = null },
            title = { Text(if (editingId == null) "New preset name" else "Rename preset") },
            text = {
                OutlinedTextField(
                    value = typedName,
                    onValueChange = { typedName = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = typedName.trim()
                    if (name.isNotEmpty()) {
                        if (editingId == null) viewModel.saveCustomPreset(name)
                        else viewModel.renameCustomPreset(editingId, name)
                        nameDialog = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { nameDialog = null }) { Text("Cancel") } },
        )
    }
    confirmDelete?.let { preset ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${preset.name}\"?") },
            text = { Text("Only this saved preset is removed. Your other profiles and settings stay intact.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCustomPreset(preset.id)
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChipsGrid(
    items: List<Preset>,
    active: Preset,
    onSelect: (Preset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { preset ->
                    FilterChip(
                        selected = active == preset,
                        onClick = { onSelect(preset) },
                        label = { Text(preset.label, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
