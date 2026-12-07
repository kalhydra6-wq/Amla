package com.amala.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.amala.app.R
import com.amala.app.viewmodel.MainViewModel

@Composable
fun AboutScreen(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Amla", style = MaterialTheme.typography.titleLarge)
                    Text("Version 1.0.0", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (ui.crashReport != null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.last_crash_report), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = ui.crashReport.orEmpty().take(3_000),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                manager.setPrimaryClip(
                                    ClipData.newPlainText("Amla crash report", ui.crashReport.orEmpty()),
                                )
                                viewModel.setMessage(context.getString(R.string.crash_copied))
                            }) {
                                Text(stringResource(R.string.copy))
                            }
                            OutlinedButton(onClick = { viewModel.clearCrashReport() }) {
                                Text(stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("What it does", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Amla detects the active audio output — Bluetooth/LE Audio headphones, " +
                            "USB DACs, wired earphones or the built-in speaker — and automatically " +
                            "applies the equalizer profile you saved for it. Band frequencies come " +
                            "directly from the device's audio stack, so the sliders match real hardware.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Source code", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "github.com/kalhydra6-wq/Amla",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/kalhydra6-wq/Amla"),
                                    ),
                                )
                            }
                        },
                    )
                    Text(
                        text = "Built with Kotlin, Jetpack Compose and Android audio effects.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
