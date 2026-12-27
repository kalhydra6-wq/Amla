package com.amala.app.ui

import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.Context
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amala.app.CrashLogger
import com.amala.app.audio.AmlaBackgroundController
import com.amala.app.R
import com.amala.app.audio.DspSelfTest
import com.amala.app.model.BackgroundMode
import com.amala.app.viewmodel.MainViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.amala.app.model.AudioSignal

@Composable
fun SettingsScreen(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }

        item { LiveLogsCard() }

        item { UsbChipInfoCard() }

        item { CompatibilityCard(ui) }

        item { DspTestCard(ui) }

        item { BackgroundCard(ui, viewModel) }

        item { SoftStartCard(ui, viewModel) }

        item { SafetyCard(ui, viewModel) }

        item { QuickControlsHelpCard() }

        item { DeviceCategorySettingsCard(ui, viewModel) }

        item { AppearanceCard(ui, viewModel) }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    SettingRow(
                        title = "Auto-detect output device",
                        subtitle = "Load the right profile when you connect Bluetooth, USB DAC or wired audio",
                        checked = ui.autoApply,
                    ) { viewModel.setAutoApply(it) }
                    SettingRow(
                        title = "Live signal chain card",
                        subtitle = "Show the now-playing and device info card on the Equalizer tab",
                        checked = ui.signalChainEnabled,
                    ) { viewModel.setSignalChainEnabled(it) }
                    SettingRow(
                        title = "Auto gain protection",
                        subtitle = "Lowers preamp as you boost EQ or bass to reduce clipping",
                        checked = ui.autoGainProtection,
                    ) { viewModel.setAutoGainProtection(it) }
                    SettingRow(
                        title = stringResource(R.string.background_keep_alive),
                        subtitle = stringResource(R.string.background_keep_alive_subtitle),
                        checked = ui.backgroundMode == BackgroundMode.ALWAYS,
                    ) { viewModel.setBackgroundMode(if (it) BackgroundMode.ALWAYS else BackgroundMode.SMART) }
                    SettingRow(
                        title = "Enable audio effects",
                        subtitle = "Bypass or engage the equalizer instantly",
                        checked = ui.effectsEnabled,
                    ) { viewModel.setEffectsEnabled(it) }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Audio engine", style = MaterialTheme.typography.titleMedium)
                    val status = ui.engineStatus
                    Text(
                        text = status?.detail ?: "Checking audio engine…",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (status?.ready == true && status.hasControl) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Text(
                        text = "${ui.bandCount} bands · ${ui.minLevel / 100} to ${ui.maxLevel / 100} dB · " +
                            "app sessions: ${status?.attachedSessions ?: 0}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val support = mapOf(
                        "Bass boost" to ui.bassBoostSupported,
                        "Surround" to ui.virtualizerSupported,
                        "Loudness" to ui.loudnessSupported,
                        "Reverb" to ui.reverbSupported,
                        "Limiter" to ui.limiterSupported,
                    )
                    Text(
                        text = support.entries.joinToString(" · ") { "${it.key}: ${if (it.value) "OK" else "unsupported"}" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val unsupported = support.filterValues { !it }.keys
                    if (unsupported.isNotEmpty()) {
                        Text(
                            text = "Unsupported on this device: ${unsupported.joinToString(", ")}. " +
                                "Amla disables only those controls, keeps the EQ and safe limits active.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (status?.hasControl == false) {
                        Text(
                            text = "Close any other equalizer app, then tap Reinitialize. Amla uses a higher " +
                                "priority so it can take control of the system equalizer.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = { viewModel.reinitializeEffects() }) {
                        Text("Reinitialize effects")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("YouTube / low volume", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "1. While the song plays, open the notification shade, expand the media " +
                            "notification and push its volume slider to maximum — YouTube has its own " +
                            "volume that can be set lower than the system volume.\n" +
                            "2. Press volume up while YouTube is playing and make sure the slider is at max.\n" +
                            "3. Turn off Battery Saver and any 'sound booster' inside YouTube.\n" +
                            "4. Use the Loudness boost slider on the Equalizer tab if EQ makes the song " +
                            "sound quieter.\n" +
                            "Amla attaches to the global output, so it works with any player that uses " +
                            "Android's normal audio output. Some apps use their own DSP and cannot be " +
                            "processed by any system equalizer.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (ui.isRealme) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Realme / Dirac sound", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Your phone has Realme's built-in Dirac sound effect. Android turns off " +
                                "third-party global EQ while a per-app effect is active. Open " +
                                "Settings → Sound & vibration → Real Sound / Sound effects and switch it " +
                                "OFF (choose 'Original'). Also turn off any equalizer or bass boost inside " +
                                "your music app, then tap Reinitialize above.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Detected devices", style = MaterialTheme.typography.titleMedium)
                    if (ui.devices.isEmpty()) {
                        Text(
                            text = "No output devices found. Connect headphones or a DAC and tap Rescan.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        ui.devices.forEach { device ->
                            Text(
                                text = "• ${device.displayName} — ${device.typeLabel}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Amla attaches effects to Android's global output mix, so the EQ applies to music, " +
                        "video and games. Some manufacturers restrict global effects; if the sound does not " +
                        "change, try reinitializing or check the device's audio settings.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CompatibilityCard(ui: MainViewModel.UiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.compat_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.compat_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(
                "Active media players: ${ui.activePlaybackSessions} · attached sessions: ${ui.engineStatus?.attachedSessions ?: 0}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DspTestCard(ui: MainViewModel.UiState) {
    var showDialog by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(DspSelfTest.isRunning) }
    val estimatedLufs by DspSelfTest.estimatedLufs.collectAsStateWithLifecycle()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.dsp_test_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.dsp_test_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.dsp_test_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            if (running) {
                Text(
                    stringResource(
                        R.string.dsp_test_loudness,
                        AudioSignal.formatEstimatedLoudness(estimatedLufs),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    stringResource(R.string.dsp_test_loudness_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { DspSelfTest.stop(); running = false },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.dsp_test_stop)) }
            } else {
                OutlinedButton(
                    onClick = { showDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.dsp_test_start)) }
            }
        }
    }
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.dsp_test_title)) },
            text = { Text(stringResource(R.string.dsp_test_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    DspSelfTest.start(ui.minLevel, ui.maxLevel)
                    running = true
                    showDialog = false
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun BackgroundCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.background_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.background_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BackgroundMode.entries.forEach { mode ->
                    val label = when (mode) {
                        BackgroundMode.ALWAYS -> stringResource(R.string.background_mode_always)
                        BackgroundMode.SMART -> stringResource(R.string.background_mode_smart)
                        BackgroundMode.MANUAL -> stringResource(R.string.background_mode_manual)
                    }
                    FilterChip(
                        selected = ui.backgroundMode == mode,
                        onClick = { viewModel.setBackgroundMode(mode) },
                        label = { Text(label) },
                    )
                }
            }
            if (ui.backgroundMode == BackgroundMode.SMART) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.background_idle), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 5, 10).forEach { minutes ->
                        FilterChip(
                            selected = ui.smartIdleMinutes == minutes,
                            onClick = { viewModel.setSmartIdleMinutes(minutes) },
                            label = { Text(stringResource(R.string.background_minutes, minutes)) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            BackgroundDiagnostics(ui.backgroundMode.label)
        }
    }
}

@Composable
private fun BackgroundDiagnostics(modeLabel: String) {
    val context = LocalContext.current
    val running by AmlaBackgroundController.running.collectAsStateWithLifecycle()
    val startedAt by AmlaBackgroundController.startedAtMs.collectAsStateWithLifecycle()
    val reason by AmlaBackgroundController.reason.collectAsStateWithLifecycle()
    val events by AmlaBackgroundController.events.collectAsStateWithLifecycle()
    val uptime = if (running && startedAt > 0L) {
        "${(System.currentTimeMillis() - startedAt) / 1_000}s"
    } else {
        "0s"
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            InfoRow(stringResource(R.string.bg_diag_title))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.bg_diag_mode, modeLabel), style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.bg_diag_uptime, uptime), style = MaterialTheme.typography.labelMedium)
            Text(
                stringResource(R.string.bg_diag_reason, reason.ifBlank { "-" }),
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.bg_diag_events), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(events.joinToString("\n") { "${it.atMs}: ${it.text}" }, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.bg_diag_battery_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                }
            }) {
                Text(stringResource(R.string.bg_diag_battery))
            }
        }
    }
}

@Composable
private fun SoftStartCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.soft_start_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.soft_start_subtitle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = ui.softStartEnabled,
                    onCheckedChange = { viewModel.setSoftStartEnabled(it) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.soft_start_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.soft_start_duration), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 3, 5).forEach { seconds ->
                    val label = when (seconds) {
                        1 -> stringResource(R.string.soft_start_1s)
                        2 -> stringResource(R.string.soft_start_2s)
                        3 -> stringResource(R.string.soft_start_3s)
                        else -> stringResource(R.string.soft_start_5s)
                    }
                    FilterChip(
                        selected = ui.softStartSeconds == seconds,
                        onClick = { viewModel.setSoftStartSeconds(seconds) },
                        enabled = ui.softStartEnabled,
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SafetyCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.safety_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.safety_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.safety_max_boost, ui.maxTotalBoostDb.toInt()),
                style = MaterialTheme.typography.labelMedium,
            )
            Slider(
                value = ui.maxTotalBoostDb,
                valueRange = 6f..24f,
                onValueChange = { viewModel.setMaxTotalBoostDb(it) },
            )
        }
    }
}

@Composable
private fun LiveLogsCard() {
    val context = LocalContext.current
    var logs by remember { mutableStateOf(CrashLogger.eventsText()) }
    LaunchedEffect(Unit) {
        while (true) {
            logs = CrashLogger.eventsText()
            delay(1_500L)
        }
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.logs_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.logs_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(
                logs,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Amla logs", logs))
                }) {
                    Text(stringResource(R.string.logs_copy))
                }
                OutlinedButton(onClick = { CrashLogger.clearEvents(); logs = CrashLogger.eventsText() }) {
                    Text(stringResource(R.string.logs_clear))
                }
            }
        }
    }
}

@Composable
private fun UsbChipInfoCard() {
    val context = LocalContext.current
    var info by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        info = runCatching {
            val sections = mutableListOf<String>()
            val usb = runCatching {
                val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
                manager.deviceList.values.joinToString("\n\n") { device ->
                    context.getString(
                        R.string.usb_info_row,
                        device.deviceName,
                        device.vendorId,
                        device.vendorId,
                        device.productId,
                        device.productId,
                        device.productName ?: "?",
                        device.manufacturerName ?: "?",
                        device.deviceClass,
                        device.interfaceCount,
                    )
                }
            }.getOrDefault("")
            sections.add(context.getString(R.string.usb_info_usb_section))
            sections.add(usb.ifBlank { context.getString(R.string.usb_info_empty) })

            val audio = runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .filter { device ->
                        device.type in setOf(
                            AudioDeviceInfo.TYPE_USB_DEVICE,
                            AudioDeviceInfo.TYPE_USB_HEADSET,
                            AudioDeviceInfo.TYPE_USB_ACCESSORY,
                            AudioDeviceInfo.TYPE_WIRED_HEADSET,
                            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        )
                    }
                    .joinToString("\n") { device ->
                        val kind = when (device.type) {
                            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB device"
                            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
                            AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB accessory"
                            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
                            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
                            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
                            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
                            else -> "Type ${device.type}"
                        }
                        context.getString(
                            R.string.usb_info_audio_row,
                            kind,
                            device.productName ?: "?",
                            device.address ?: "?",
                            device.channelCounts.joinToString("/"),
                            device.sampleRates.joinToString("/"),
                        )
                    }
            }.getOrDefault("")
            sections.add(context.getString(R.string.usb_info_audio_section))
            sections.add(audio.ifBlank { context.getString(R.string.usb_info_audio_empty) })
            sections.joinToString("\n\n")
        }.getOrDefault(context.getString(R.string.usb_info_empty))
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.usb_info_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.usb_info_body), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(info, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("USB chip info", info))
            }) {
                Text(stringResource(R.string.usb_info_copy))
            }
        }
    }
}

@Composable
private fun DeviceCategorySettingsCard(
    ui: com.amala.app.viewmodel.MainViewModel.UiState,
    viewModel: com.amala.app.viewmodel.MainViewModel,
) {
    val context = LocalContext.current
    val prefs = com.amala.app.data.AmlaPreferences(
        com.amala.app.data.SharedPreferencesStore(context),
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Device audio settings", style = MaterialTheme.typography.titleMedium)
            Text(
                "Independent auto-apply and default starting preset for each output family. " +
                    "Specific devices keep their own saved EQ profiles in Device-wise EQ.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            com.amala.app.model.AudioCategorySetting.entries
                .filterNot { it == com.amala.app.model.AudioCategorySetting.OTHER }
                .forEach { category ->
                    val auto = prefs.categoryAutoApply(category)
                    val presetKey = prefs.categoryPreset(category)
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(category.label, style = MaterialTheme.typography.titleSmall)
                            Switch(checked = auto, onCheckedChange = { viewModel.setCategoryAutoApply(category, it) })
                        }
                        Text(
                            "Auto-apply: ${if (auto) "on" else "off"} · Default: " +
                                (presetKey?.let { com.amala.app.model.Preset.fromKey(it).label } ?: "device default"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf<String?>(null, "FLAT", "BASS_BOOST", "VOCAL", "ROCK").forEach { key ->
                                FilterChip(
                                    selected = presetKey == key,
                                    onClick = { viewModel.setCategoryPreset(category, key) },
                                    label = {
                                        Text(
                                            key?.let { com.amala.app.model.Preset.fromKey(it).label }
                                                ?: "Device default",
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
        }
    }
}

@Composable
private fun QuickControlsHelpCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Quick controls", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            InfoLine(
                "Notification",
                "Amla's persistent notification has EQ on/off, previous/next preset and bass +/- buttons. " +
                    "It works even when the app is closed.",
            )
            InfoLine(
                "Home-screen widget",
                "Add the Amla widget to your home screen. Tap EQ ON/OFF to bypass the sound, " +
                    "tap the preset name to open Amla, or tap Next to cycle presets.",
            )
            InfoLine(
                "Quick Settings tile",
                "Add the Amla tile from the Quick Settings edit screen. The tile is highlighted " +
                    "when the equalizer is active.",
            )
        }
    }
}

@Composable
private fun InfoRow(text: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.width(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun InfoLine(title: String, body: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Icon(
            Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
