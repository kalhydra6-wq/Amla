package com.amala.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.audio.LiveInputProbe
import com.amala.app.audio.NowPlayingRepository
import com.amala.app.audio.SpectrumAnalyzer
import com.amala.app.audio.UsbDeviceLookup
import com.amala.app.model.AudioDevice
import com.amala.app.model.AudioSignal
import com.amala.app.model.DeviceCategory
import com.amala.app.model.NowPlayingInfo
import com.amala.app.model.UsbIdentity
import com.amala.app.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignalChainCard(ui: MainViewModel.UiState) {
    val context = LocalContext.current
    val nowPlaying by NowPlayingRepository.state.collectAsStateWithLifecycle()
    val probe by LiveInputProbe.state.collectAsStateWithLifecycle()
    val spectrum by SpectrumAnalyzer.state.collectAsStateWithLifecycle()
    val device = ui.selectedDevice ?: ui.activeDevice
    var showInfo by remember { mutableStateOf(false) }
    var showPath by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var hasRecord by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val requestRecord = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRecord = granted
        if (granted) LiveInputProbe.start()
    }

    LaunchedEffect(Unit) { NowPlayingRepository.refresh(context) }
    LaunchedEffect(device?.id) { NowPlayingRepository.refresh(context) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        NowPlayingRepository.refresh(context)
        if (hasRecord) LiveInputProbe.start()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { LiveInputProbe.stop() }
    DisposableEffect(hasRecord) {
        if (hasRecord) LiveInputProbe.start()
        onDispose { LiveInputProbe.stop() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            LiveInputProbe.refresh()
            delay(700)
        }
    }

    val rate = outputRate(context, device)
    val encoding = device?.encodings
        ?.filter { AudioSignal.bitDepth(it) != null }
        ?.maxByOrNull { AudioSignal.bitDepth(it) ?: 0 }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.60f),
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    ),
                ),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(1.dp),
    ) {
        Card(shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                // Compact header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.signal_chain_short),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { showInfo = true },
                    )
                }
                Text(
                    device?.displayName ?: stringResource(R.string.signal_no_device),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    usbLine(context, device, ui.deviceBrand),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(8.dp))
                NowPlayingCompact(nowPlaying, context)

                Spacer(Modifier.height(10.dp))
                SignalPath(
                    inputRate = probe.sampleRateHz,
                    outputRate = rate,
                    encoding = encoding,
                    device = device,
                    active = ui.effectsEnabled && ui.engineStatus?.hasControl == true,
                    hasRecord = hasRecord,
                    onRequestRecord = { requestRecord.launch(Manifest.permission.RECORD_AUDIO) },
                )

                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Pill(AudioSignal.formatRateCompact(rate))
                    Pill(AudioSignal.formatDepth(encoding))
                    Pill(AudioSignal.formatChannels(device?.channelCounts?.maxOrNull()))
                    Pill(AudioSignal.codecName(encoding))
                    Pill(AudioSignal.formatLatency(outputLatencyMs(context)))
                    device?.category?.displayName?.let { Pill(it) }
                }

                Spacer(Modifier.height(8.dp))
                EffectPills(ui)

                Spacer(Modifier.height(6.dp))
                SignalRow(probe.peakMdB ?: spectrum.levelDbFs?.let { (it * 100).toInt() })

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showPath = true }) {
                        Text(stringResource(R.string.output_path_short), style = MaterialTheme.typography.labelSmall)
                    }
                    device?.let {
                        TextButton(onClick = { showDetails = true }) {
                            Text(stringResource(R.string.signal_details_short), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    if (showInfo) {
        InfoDialog(onDismiss = { showInfo = false })
    }
    if (showPath) {
        PathDialog(onDismiss = { showPath = false })
    }
    if (showDetails && device != null) {
        DetailsDialog(device = device, onDismiss = { showDetails = false })
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
private fun NowPlayingCompact(info: NowPlayingInfo, context: Context) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val bitmap = info.artwork as? Bitmap
        val artModifier = Modifier.size(36.dp).clip(RoundedCornerShape(7.dp))
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = artModifier)
        } else {
            Box(artModifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(info.title ?: AudioSignal.NA, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(info.artist, info.sourceApp).joinToString(" · ").ifBlank { AudioSignal.NA },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!info.permissionGranted) {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }) {
                Text(stringResource(R.string.enable_track_info_short), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun SignalPath(
    inputRate: Int?,
    outputRate: Int?,
    encoding: Int?,
    device: AudioDevice?,
    active: Boolean,
    hasRecord: Boolean,
    onRequestRecord: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "dsp")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "flow",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(0.42f)) {
            MiniLine("IN", AudioSignal.formatRateCompact(inputRate))
            MiniLine("", AudioSignal.NA)
            if (!hasRecord) {
                Text(
                    stringResource(R.string.live_rate_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.clickable { onRequestRecord() },
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(0.30f),
        ) {
            Box(
                Modifier
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    if (active) "DSP" else "OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "→",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = shift.dp),
            )
        }
        Column(Modifier.weight(0.42f)) {
            MiniLine("OUT", AudioSignal.formatRateCompact(outputRate))
            MiniLine("", AudioSignal.formatDepth(encoding))
        }
    }
}

@Composable
private fun MiniLine(label: String, value: String) {
    Row {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EffectPills(ui: MainViewModel.UiState) {
    val effects = buildList {
        add(if (ui.effectsEnabled && ui.engineStatus?.hasControl == true) "DSP ON" else "DSP OFF")
        add("EQ")
        if (ui.profile.bassBoost > 0) add("Bass")
        if (ui.profile.virtualizer > 0) add("Surround")
        if (ui.profile.loudness > 0) add("Loudness")
        if (ui.profile.reverb > 0) add("Reverb")
        if (ui.profile.limiterEnabled) add("Limiter")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        effects.forEach { Pill(it) }
    }
}

@Composable
private fun SignalRow(peakMdB: Int?) {
    val silent = peakMdB != null && peakMdB < -8_000
    val text = when {
        peakMdB == null -> AudioSignal.NA
        silent -> stringResource(R.string.signal_silent)
        else -> "${String.format(java.util.Locale.US, "%.1f", peakMdB / 100f)} dBFS · " +
            AudioSignal.signalStatus(peakMdB)
    }
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (peakMdB != null && !silent) {
        Spacer(Modifier.height(2.dp))
        LinearProgressIndicator(
            progress = { ((peakMdB + 8_000) / 8_000f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun InfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.signal_chain_short)) },
        text = { Text(stringResource(R.string.signal_info)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.signal_close)) } },
    )
}

@Composable
private fun PathDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.output_path_title)) },
        text = {
            Column {
                Text(stringResource(R.string.output_path_bitperfect))
                Text(stringResource(R.string.output_path_xruns))
                Text(stringResource(R.string.output_path_loudness))
                Text(stringResource(R.string.output_path_note))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.signal_close)) } },
    )
}

@Composable
private fun DetailsDialog(device: AudioDevice, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.signal_details)) },
        text = {
            Column {
                Text(device.displayName, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.signal_details_rates, AudioSignal.formatRates(device.sampleRates)))
                Text(stringResource(R.string.signal_details_formats, AudioSignal.formatCodecs(device.encodings)))
                val channels = device.channelCounts.distinct().sorted().joinToString(", ")
                Text(
                    stringResource(
                        R.string.signal_details_channels,
                        channels.ifBlank { stringResource(R.string.signal_details_empty) },
                    ),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.signal_close)) } },
    )
}

private fun usbLine(context: Context, device: AudioDevice?, brand: String?): String {
    if (device == null) return stringResourceCompat(context, R.string.signal_no_device)
    val usb: UsbIdentity? = UsbDeviceLookup.find(context, device)
    if (usb != null) {
        return listOfNotNull(
            brand ?: usb.manufacturer,
            "VID ${AudioSignal.formatVendorId(usb.vendorId)}",
            "PID ${AudioSignal.formatVendorId(usb.productId)}",
        ).joinToString(" · ")
    }
    return if (device.category == DeviceCategory.USB_DAC) {
        "${device.typeLabel} · VID/PID N/A"
    } else {
        device.typeLabel
    }
}

private fun stringResourceCompat(context: Context, id: Int): String = context.getString(id)

private fun outputRate(context: Context, device: AudioDevice?): Int? {
    val property = runCatching {
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
    }.getOrNull()
    if (property != null && property > 0) return property
    return device?.sampleRates?.maxOrNull()?.takeIf { it > 0 }
}

private fun outputLatencyMs(context: Context): Float? {
    val manager = runCatching {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }.getOrNull() ?: return null
    val rate = runCatching {
        manager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
    }.getOrNull() ?: return null
    val frames = runCatching {
        manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
    }.getOrNull() ?: return null
    if (rate <= 0 || frames <= 0) return null
    return frames * 1_000f / rate
}
