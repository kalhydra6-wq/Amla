package com.amala.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.data.BackupRepository
import com.amala.app.viewmodel.MainViewModel

/** Local-only backup and restore. Import merges and never deletes existing data. */
@Composable
fun BackupScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val repo = remember(context) { BackupRepository(context) }
    var status by remember { mutableStateOf("") }

    val pickFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            val result = if (text != null) repo.importText(text) else null
            if (result == null) {
                status = "This file is not a valid Amla backup."
            } else {
                viewModel.refreshSavedData()
                status = "Restored ${result.settings} settings, ${result.customPresets} custom presets, " +
                    "${result.deviceProfiles} device profiles and ${result.hearingResults} hearing results. " +
                    "Existing data was kept."
            }
        }.onFailure { error ->
            status = "Import failed: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Backup & restore", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("100% local", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Amla has no internet permission and no cloud backup. Exports contain your settings, " +
                        "custom EQ presets, device-wise profiles and hearing-screening history as plain local text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        runCatching {
                            val file = repo.saveLocalCopy()
                            status = if (file != null) {
                                "Saved to app files: ${file.name}"
                            } else {
                                "Could not write local backup file."
                            }
                        }.onFailure { status = "Export failed: ${it.message}" }
                    },
                    Modifier.fillMaxWidth(),
                ) { Text("Save backup to phone storage") }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(repo.shareIntent(repo.exportText()))
                        }.onFailure { status = "No share target available." }
                    },
                    Modifier.fillMaxWidth(),
                ) { Text("Share / copy backup text") }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Restore", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Pick a previously exported Amla backup file. Restore merges saved records with your " +
                        "current data — it never wipes existing presets or settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { pickFile.launch("text/*") },
                    Modifier.fillMaxWidth(),
                ) { Text("Import backup file") }
            }
        }

        if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            "Currently stored: ${ui.customPresets.size} custom presets · ${ui.deviceProfiles.size} device profiles · " +
                "${ui.hearingResults.size} hearing results",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
