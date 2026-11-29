package com.amala.app.ui

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.ClipboardManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.amala.app.model.AutoEqMath
import com.amala.app.model.ProfileMath
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.audio.SpectrumAnalyzer
import com.amala.app.audio.CaptureEngine
import com.amala.app.audio.AmlaCaptureService
import com.amala.app.audio.ProjectionHolder
import com.amala.app.model.SpectrumMath
import android.content.Intent
import android.app.Activity
import android.os.Build
import android.media.projection.MediaProjectionManager
import android.net.Uri
import com.amala.app.viewmodel.MainViewModel

@Composable
fun AmlaAIScreen(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    val context = LocalContext.current
    val snapshot by SpectrumAnalyzer.state.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setAiEnabled(granted)
    }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showCaptureDialog by remember { mutableStateOf(false) }
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
            val projection = runCatching {
                manager?.getMediaProjection(result.resultCode, result.data!!)
            }.getOrNull()
            ProjectionHolder.projection = projection
            AmlaCaptureService.start(context)
            if (projection != null && !CaptureEngine.isRunning) CaptureEngine.start(projection)
        } else {
            viewModel.setAiEnabled(false)
        }
    }
    // Binder call: compute once, not on every 20 fps spectrum update.
    val declaredPermissions = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions?.joinToString(",") ?: "none"
        }.getOrDefault("N/A")
    }
    val permissionGranted = remember(context) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }
    // The diagnostics panel is opt-in; don't re-read Visualizer state on every FFT frame.
    val diagnosticsText = remember(showDiagnostics, snapshot.status, declaredPermissions, permissionGranted) {
        if (showDiagnostics) {
            SpectrumAnalyzer.diagnostics(permissionGranted, declaredPermissions).formatted()
        } else {
            ""
        }
    }

    DisposableEffect(Unit) {
        onDispose { SpectrumAnalyzer.stop() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.tickAutoEq(SpectrumAnalyzer.state.value)
            delay(1_000)
        }
    }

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
                            modifier = Modifier.width(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ai_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.ai_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Live analysis", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = ui.aiEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.setAiEnabled(enabled)
                                }
                            },
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !CaptureEngine.isRunning) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showCaptureDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.ai_enable_capture))
                        }
                    }
                    if (!permissionGranted) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.ai_permission_needed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + context.packageName),
                                    ),
                                )
                            }
                        }) {
                            Text(stringResource(R.string.ai_open_settings))
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AiSun(active = ui.autoEqEnabled && snapshot.status == SpectrumAnalyzer.STATUS_ANALYSING)
                        Spacer(Modifier.width(10.dp))
                        Text(snapshot.status, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.ai_source, SpectrumAnalyzer.activeSource()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        val relative = snapshot.relativeDb
                        SpectrumMath.bandNames.forEachIndexed { index, name ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val value = relative.getOrNull(index) ?: 0f
                                val normalized = ((value + 12f) / 24f).coerceIn(0f, 1f)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height((10f + normalized * 70f).dp)
                                        .background(
                                            if (value >= 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.tertiary,
                                            MaterialTheme.shapes.extraSmall,
                                        ),
                                )
                                Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(
                            R.string.ai_stats,
                            snapshot.levelDbFs?.let { String.format(java.util.Locale.US, "%.1f", it) }
                                ?: stringResource(R.string.ai_na),
                            String.format(java.util.Locale.US, "%.1f", snapshot.centroidHz / 1000f),
                            String.format(java.util.Locale.US, "%.1f", snapshot.dynamicRangeDb),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-EQ", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Switch(
                            checked = ui.autoEqEnabled,
                            onCheckedChange = { viewModel.setAutoEqEnabled(it) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.ai_reason, ui.aiReason), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AutoEqMath.targets.toList()) { target ->
                            FilterChip(
                                selected = ui.autoEqTarget == target.key,
                                onClick = { viewModel.setAutoEqTarget(target.key) },
                                label = { Text(target.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.ai_strength, (ui.autoEqStrength * 100).toInt()), style = MaterialTheme.typography.labelMedium)
                    androidx.compose.material3.Slider(
                        value = ui.autoEqStrength,
                        valueRange = 0f..1f,
                        onValueChange = { viewModel.setAutoEqStrength(it) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { viewModel.toggleAutoEqLock() }, modifier = Modifier.weight(1f)) {
                            Text(if (ui.autoEqLocked) "Unlock" else "Lock")
                        }
                        OutlinedButton(onClick = { viewModel.clearAiOffsets() }, modifier = Modifier.weight(1f)) {
                            Text("Reset")
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.ai_graph), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    AiGraph(ui)
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    TextButton(onClick = { showDiagnostics = !showDiagnostics }) {
                        Text(stringResource(R.string.ai_diagnostics))
                    }
                    if (showDiagnostics) {
                        Text(diagnosticsText, style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = {
                            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            manager.setPrimaryClip(ClipData.newPlainText("Amla AI diagnostics", diagnosticsText))
                        }) {
                            Text(stringResource(R.string.ai_copy))
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.ai_calibration), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.ai_calibration_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.ai_calibration_result, ui.calibrationResult),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.runCalibration() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.ai_calibrate))
                    }
                }
            }
        }
    }

    if (showCaptureDialog) {
        AlertDialog(
            onDismissRequest = { showCaptureDialog = false },
            title = { Text(stringResource(R.string.ai_enable_capture)) },
            text = { Text(stringResource(R.string.ai_capture_dialog)) },
            confirmButton = {
                TextButton(onClick = {
                    showCaptureDialog = false
                    val manager = context.getSystemService(MediaProjectionManager::class.java)
                    manager?.let { projectionLauncher.launch(it.createScreenCaptureIntent()) }
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showCaptureDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun AiSun(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "ai-sun")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (active) 2_400 else 8_000), RepeatMode.Restart),
        label = "spin",
    )
    val color = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    Canvas(modifier = Modifier.size(42.dp)) {
        val offsetRad = (if (active) angle else 0f) * Math.PI.toFloat() / 180f
        for (i in 0 until 8) {
            val a = (i * 45f) * Math.PI.toFloat() / 180f + offsetRad
            val start = Offset(center.x + cos(a) * size.minDimension * 0.22f, center.y + sin(a) * size.minDimension * 0.22f)
            val end = Offset(center.x + cos(a) * size.minDimension * 0.44f, center.y + sin(a) * size.minDimension * 0.44f)
            drawLine(color, start, end, strokeWidth = if (active) 3f else 2f)
        }
        drawCircle(color, radius = size.minDimension * 0.18f)
        drawCircle(surfaceColor, radius = size.minDimension * 0.08f)
    }
}

@Composable
private fun AiGraph(ui: MainViewModel.UiState) {
    val manual = ui.profile.bands
    val ai = ui.profile.aiOffsets
    val final = ui.effectiveBands
    val manualColor = MaterialTheme.colorScheme.primary
    val aiColor = MaterialTheme.colorScheme.tertiary
    val finalColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        fun drawLine(values: List<Int>, color: Color, width: Float) {
            if (values.size < 2) return
            val step = size.width / (values.size - 1)
            for (i in 0 until values.size - 1) {
                val y1 = size.height * (0.5f - (values[i].coerceIn(-1_500, 1_500) / 1_500f) * 0.45f)
                val y2 = size.height * (0.5f - (values[i + 1].coerceIn(-1_500, 1_500) / 1_500f) * 0.45f)
                drawLine(color, Offset(i * step, y1), Offset((i + 1) * step, y2), strokeWidth = width)
            }
        }
        drawLine(manual, manualColor, 4f)
        val mappedAi = ProfileMath.resample(ai.map { it.toFloat() }, manual.size).map { it.toInt() }
        drawLine(mappedAi, aiColor, 4f)
        drawLine(final, finalColor, 2f)
    }
}
