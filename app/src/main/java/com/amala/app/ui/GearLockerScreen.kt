package com.amala.app.ui

import android.graphics.BitmapFactory
import android.widget.DatePicker
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.data.GearItem
import com.amala.app.model.AudioDevice
import com.amala.app.model.GearType
import com.amala.app.model.Preset
import com.amala.app.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun GearLockerScreen(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    var editing by remember { mutableStateOf<GearItem?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.gear_title), style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.gear_info), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { editing = blankGear() }) {
                        Text(stringResource(R.string.gear_add))
                    }
                }
            }
        }

        if (ui.gearItems.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.gear_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        items(ui.gearItems.size) { index ->
            val gear = ui.gearItems[index]
            GearCard(gear, viewModel, onEdit = { editing = gear })
        }
    }

    ui.gearPrompt?.let { device ->
        GearPromptDialog(device, viewModel)
    }

    editing?.let { item ->
        GearEditorDialog(
            initial = item,
            onDismiss = { editing = null },
            onSave = { saved, photo -> viewModel.saveGear(saved, photo); editing = null },
        )
    }
}

@Composable
private fun GearCard(gear: GearItem, viewModel: MainViewModel, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val bitmap = remember(gear.photoPath) {
                    gear.photoPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(52.dp)
                            .then(Modifier),
                    )
                } else {
                    Spacer(Modifier.width(4.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(gear.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${gearTypeLabel(GearType.fromKey(gear.typeKey))} · " +
                            Preset.fromKey(gear.linkedPreset).label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            gear.purchaseDateMillis?.let { millis ->
                Spacer(Modifier.height(6.dp))
                Text(
                    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (gear.notes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(gear.notes, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { viewModel.setPreset(Preset.fromKey(gear.linkedPreset)) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.gear_apply), style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.gear_edit), style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { viewModel.duplicateGear(gear) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.gear_duplicate), style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { viewModel.deleteGear(gear) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.gear_delete), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun GearPromptDialog(device: AudioDevice, viewModel: MainViewModel) {
    var type by remember { mutableStateOf(GearType.suggest(device.category)) }
    AlertDialog(
        onDismissRequest = { viewModel.dismissGearPrompt() },
        title = { Text(stringResource(R.string.gear_prompt_title)) },
        text = {
            Column {
                Text(stringResource(R.string.gear_prompt_message, device.displayName))
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GearType.entries.toList()) { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(gearTypeLabel(option)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.confirmGearPrompt(type) }) {
                Text(stringResource(R.string.gear_prompt_add, gearTypeLabel(type)))
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.dismissGearPrompt() }) {
                Text(stringResource(R.string.gear_prompt_skip))
            }
        },
    )
}

@Composable
private fun GearEditorDialog(
    initial: GearItem,
    onDismiss: () -> Unit,
    onSave: (GearItem, android.net.Uri?) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var type by remember { mutableStateOf(GearType.fromKey(initial.typeKey)) }
    var notes by remember { mutableStateOf(initial.notes) }
    var preset by remember { mutableStateOf(Preset.fromKey(initial.linkedPreset)) }
    var dateMillis by remember { mutableLongStateOf(initial.purchaseDateMillis ?: 0L) }
    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val context = LocalContext.current
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        photoUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) stringResource(R.string.gear_add) else stringResource(R.string.gear_edit)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.gear_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.gear_type), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GearType.entries.toList()) { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(gearTypeLabel(option)) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.gear_photo_info),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { pickPhoto.launch("image/*") }) {
                    Text(stringResource(R.string.gear_pick_photo))
                }
                TextButton(onClick = {
                    val now = Calendar.getInstance()
                    android.app.DatePickerDialog(
                        context,
                        { _: DatePicker, year: Int, month: Int, day: Int ->
                            val cal = Calendar.getInstance()
                            cal.set(year, month, day)
                            dateMillis = cal.timeInMillis
                        },
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH),
                        now.get(Calendar.DAY_OF_MONTH),
                    ).show()
                }) {
                    Text(
                        if (dateMillis == 0L) stringResource(R.string.gear_pick_date)
                        else SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(dateMillis)),
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.gear_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.gear_preset), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Preset.entries.toList()) { option ->
                        FilterChip(
                            selected = preset == option,
                            onClick = { preset = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) return@TextButton
                onSave(
                    initial.copy(
                        name = name.trim(),
                        typeKey = type.key,
                        notes = notes.trim(),
                        linkedPreset = preset.name,
                        purchaseDateMillis = dateMillis.takeIf { it != 0L },
                    ),
                    photoUri,
                )
            }) {
                Text(stringResource(R.string.gear_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.gear_cancel)) }
        },
    )
}

@Composable
private fun gearTypeLabel(type: GearType): String = when (type) {
    GearType.IEM -> stringResource(R.string.gear_type_iem)
    GearType.EARBUDS -> stringResource(R.string.gear_type_earbuds)
    GearType.OVER_EAR -> stringResource(R.string.gear_type_over_ear)
    GearType.SPEAKER -> stringResource(R.string.gear_type_speaker)
    GearType.DAC -> stringResource(R.string.gear_type_dac)
    GearType.OTHER -> stringResource(R.string.gear_type_other)
}

private fun blankGear(): GearItem = GearItem(name = "", typeKey = GearType.OTHER.key)
