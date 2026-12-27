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
import com.amala.app.data.DeviceProfileEntry
import com.amala.app.model.AudioDevices
import com.amala.app.viewmodel.MainViewModel
import java.util.Date

/** Device-wise EQ profile manager (feature 9). Each output keeps independent settings. */
@Composable
fun DeviceProfilesScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var nameDialog by remember { mutableStateOf<Triple<String, String, String>?>(null) } // title, initial, target
    var typedName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<DeviceProfileEntry?>(null) }
    var duplicateFrom by remember { mutableStateOf<DeviceProfileEntry?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Device-wise EQ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Amla keeps a separate saved EQ for every Bluetooth earbud, wired headphone, " +
                "USB DAC, Bluetooth speaker and phone speaker. Connecting a device restores only its own profile.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Connected outputs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (ui.devices.isEmpty()) {
                    Text("No audio outputs reported yet.", style = MaterialTheme.typography.bodySmall)
                }
                ui.devices.forEach { device ->
                    val kind = AudioDevices.deviceKind(device)
                    val saved = ui.deviceProfiles.firstOrNull { it.deviceId == device.id }
                    val isActive = ui.activeDevice?.id == device.id
                    Text(
                        "${if (isActive) "● " else "○ "}${device.displayName} · ${kind.label}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Profile: ${saved?.profileName ?: "not created yet"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (saved == null) {
                        OutlinedButton(onClick = {
                            typedName = "${device.displayName} EQ"
                            nameDialog = Triple("Create profile for ${device.displayName}", typedName, device.id)
                        }) {
                            Text("Create new profile for this device")
                        }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Saved device profiles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                if (ui.deviceProfiles.isEmpty()) {
                    Text(
                        "No saved profiles yet. Connect an audio device and create one, or save your current curve from Home.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ui.deviceProfiles.forEach { entry ->
                    Spacer(Modifier.height(12.dp))
                    Text(entry.profileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${entry.displayName} · ${entry.profile.preset.label}" +
                            if (entry.lastUsedMs > 0) " · last used ${java.text.DateFormat.getDateTimeInstance().format(Date(entry.lastUsedMs))}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { viewModel.applyDeviceProfile(entry.deviceId) }) { Text("Apply") }
                        TextButton(onClick = {
                            typedName = entry.profileName
                            nameDialog = Triple("Rename profile", typedName, "rename:${entry.deviceId}")
                        }) { Text("Rename") }
                        TextButton(onClick = { duplicateFrom = entry }) { Text("Duplicate") }
                        TextButton(onClick = { confirmDelete = entry }) { Text("Delete") }
                    }
                }
            }
        }
    }

    nameDialog?.let { (title, initial, target) ->
        AlertDialog(
            onDismissRequest = { nameDialog = null },
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = typedName,
                    onValueChange = { typedName = it },
                    label = { Text("Profile name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = typedName.trim()
                    if (name.isEmpty()) return@TextButton
                    if (target.startsWith("rename:")) {
                        viewModel.renameDeviceProfile(target.removePrefix("rename:"), name)
                    } else {
                        val device = ui.devices.firstOrNull { it.id == target }
                        viewModel.createDeviceProfile(
                            deviceId = target,
                            displayName = device?.displayName ?: DeviceProfileStorePrettyName(target),
                            profileName = name,
                        )
                    }
                    nameDialog = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { nameDialog = null }) { Text("Cancel") } },
        )
    }

    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${entry.profileName}\"?") },
            text = { Text("Removes the saved EQ for ${entry.displayName}. Other devices are untouched.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDeviceProfile(entry.deviceId)
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }

    duplicateFrom?.let { source ->
        AlertDialog(
            onDismissRequest = { duplicateFrom = null },
            title = { Text("Duplicate profile") },
            text = {
                Column {
                    Text("Copy \"${source.profileName}\" to another connected device ID:")
                    Spacer(Modifier.height(6.dp))
                    ui.devices.filter { it.id != source.deviceId }.forEach { device ->
                        TextButton(onClick = {
                            viewModel.duplicateDeviceProfile(source.deviceId, device.id, device.displayName)
                            duplicateFrom = null
                        }) { Text(device.displayName) }
                    }
                    if (ui.devices.none { it.id != source.deviceId }) {
                        Text(
                            "Connect a second audio device to duplicate onto it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { duplicateFrom = null }) { Text("Close") } },
        )
    }
}

private fun DeviceProfileStorePrettyName(deviceId: String): String =
    com.amala.app.data.DeviceProfileStore.prettyDeviceName(deviceId)
