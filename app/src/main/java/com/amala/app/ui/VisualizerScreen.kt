package com.amala.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.audio.CaptureEngine
import com.amala.app.audio.PlayerVisualizerSource
import com.amala.app.audio.ProjectionHolder
import com.amala.app.audio.SpectrumAnalyzer
import com.amala.app.viewmodel.MainViewModel
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class VisualizerMode(val label: String) {
    WAVEFORM("Waveform"),
    BARS("Bars"),
    CIRCULAR("Circular"),
    PARTICLES("Particles"),
}

private data class LiveFrame(
    val waveform: ByteArray,
    val bins: FloatArray,
    val levelDbFs: Float?,
    val source: String,
    val fresh: Boolean,
)

private data class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var radius: Float, var alpha: Float,
)

/**
 * Live visualizer driven by real PCM:
 *  - Amla Player's own Media3 PCM tap (works even when OEM blocks Visualizer(0))
 *  - Android Visualizer API (when supported)
 *  - Consent-based MediaProjection PCM capture (other apps' audio)
 */
@Composable
fun VisualizerScreen(
    viewModel: MainViewModel,
    onOpenPlayer: () -> Unit = {},
) {
    val context = LocalContext.current
    val playerFrame by PlayerVisualizerSource.state.collectAsStateWithLifecycle()
    val spectrum by SpectrumAnalyzer.state.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(VisualizerMode.BARS) }
    var source by remember { mutableStateOf("Amla Player PCM") }
    var status by remember {
        mutableStateOf("Play a local song in Amla Player, or grant audio capture to visualise other apps' music.")
    }
    var captureRunning by remember { mutableStateOf(CaptureEngine.isRunning) }
    var tick by remember { mutableStateOf(0L) }
    val particles = remember { mutableStateListOf<Particle>() }

    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            kotlinx.coroutines.delay(300L)
        }
    }
    DisposableEffect(Unit) {
        onDispose { SpectrumAnalyzer.stop() }
    }

    val now = if (tick > 0L) tick else System.currentTimeMillis()
    val playerFresh = playerFrame.atMs > 0L && now - playerFrame.atMs < 600L
    val spectrumFresh = spectrum.status == SpectrumAnalyzer.STATUS_ANALYSING &&
        spectrum.bins.any { it > 0.02f }
    val live = when {
        playerFresh -> LiveFrame(playerFrame.waveform, playerFrame.bins, playerFrame.levelDbFs, "Amla Player PCM", true)
        spectrumFresh -> LiveFrame(spectrum.waveform, spectrum.bins, spectrum.levelDbFs, "Device / capture PCM", true)
        else -> LiveFrame(ByteArray(0), FloatArray(48), null, source, false)
    }

    val requestCapture = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            status = "Audio capture permission cancelled — Amla Player PCM still works."
            return@rememberLauncherForActivityResult
        }
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching {
            @Suppress("DEPRECATION")
            manager.getMediaProjection(result.resultCode, result.data!!)
        }.getOrNull()
        if (projection == null) {
            status = "Could not obtain audio capture permission."
            return@rememberLauncherForActivityResult
        }
        ProjectionHolder.projection = projection
        SpectrumAnalyzer.setAudioActive(true, "visualizer capture")
        SpectrumAnalyzer.startCapture(48_000)
        // MediaProjection audio capture needs a foreground service on Android 12+.
        runCatching { com.amala.app.audio.AmlaCaptureService.start(context, enableDsp = false) }
        captureRunning = CaptureEngine.isRunning || ProjectionHolder.projection != null
        source = "MediaProjection PCM"
        status = "Audio capture active — playing music in any capture-enabled app drives the visualizer."
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Live visualizer", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Real PCM from Amla Player, Android's Visualizer API, or consent-based audio capture. " +
                "Nothing is recorded or stored.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisualizerMode.entries.forEach { item ->
                FilterChip(
                    selected = mode == item,
                    onClick = { mode = item },
                    label = { Text(item.label, maxLines = 1, fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    // Try Visualizer API; on OEM failure, keep using the Player PCM tap.
                    SpectrumAnalyzer.setAudioActive(true, "visualizer")
                    val ok = SpectrumAnalyzer.start()
                    status = if (ok) {
                        source = "Android Visualizer"
                        "Visualizer(0) active on the global audio mix."
                    } else {
                        val reason = SpectrumAnalyzer.diagnostics(true).reason
                        "Visualizer(0) blocked on this phone ($reason). " +
                            "Play music in Amla Player or use audio capture below."
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Try system visualizer", maxLines = 1) }
            if (!captureRunning) {
                Button(
                    onClick = {
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        requestCapture.launch(manager.createScreenCaptureIntent())
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Capture other apps", maxLines = 1) }
            } else {
                OutlinedButton(
                    onClick = {
                        context.stopService(Intent(context, com.amala.app.audio.AmlaCaptureService::class.java))
                        CaptureEngine.stop()
                        ProjectionHolder.projection?.stop()
                        ProjectionHolder.projection = null
                        captureRunning = false
                        SpectrumAnalyzer.setAudioActive(false, "idle")
                        status = "Audio capture stopped. Amla Player PCM still works."
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Stop capture", maxLines = 1) }
            }
        }
        Text(
            status,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        OutlinedButton(onClick = onOpenPlayer, modifier = Modifier.fillMaxWidth()) {
            Text("Open Amla Player to play a local song")
        }
        Text(
            "Android shows a 'record or cast your screen' prompt before audio capture from other apps. " +
                "Amla uses it only for in-memory PCM analysis/visualization — no screenshots, no recording, no internet.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                val accent = MaterialTheme.colorScheme.primary
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                Canvas(Modifier.fillMaxWidth().height(280.dp)) {
                    val w = size.width
                    val h = size.height
                    when (mode) {
                        VisualizerMode.WAVEFORM -> {
                            drawLine(muted.copy(alpha = 0.25f), Offset(0f, h / 2), Offset(w, h / 2), 1f)
                            val samples = live.waveform
                            if (samples.isNotEmpty()) {
                                val step = w / samples.size
                                var prevY = h / 2
                                samples.forEachIndexed { i, byte ->
                                    val x = i * step
                                    val y = h / 2 + (byte.toInt().coerceIn(-128, 127) / 128f) * (h * 0.44f)
                                    drawLine(accent, Offset(x, prevY), Offset(x + step, y), 2.5f)
                                    prevY = y
                                }
                            }
                        }
                        VisualizerMode.BARS -> {
                            val bins = live.bins
                            val count = bins.size.coerceAtLeast(1)
                            val slot = w / count
                            val barW = (slot * 0.68f).coerceAtLeast(2f)
                            bins.forEachIndexed { index, value ->
                                val barH = (value * h * 0.88f).coerceAtMost(h)
                                val x = index * slot + (slot - barW) / 2
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.45f + 0.55f * value),
                                    topLeft = Offset(x, h - barH),
                                    size = androidx.compose.ui.geometry.Size(barW, barH),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2),
                                )
                            }
                        }
                        VisualizerMode.CIRCULAR -> {
                            val cx = w / 2
                            val cy = h / 2
                            val radius = minOf(w, h) * 0.25f
                            val bins = live.bins
                            drawCircle(accent.copy(alpha = 0.12f), radius * 1.55f, Offset(cx, cy))
                            drawCircle(accent.copy(alpha = 0.55f), radius * 1.12f, Offset(cx, cy), style = Stroke(2f))
                            bins.forEachIndexed { index, value ->
                                val angle = index * (360f / bins.size) - 90f
                                val rad = Math.toRadians(angle.toDouble()).toFloat()
                                val len = 12f + value * minOf(w, h) * 0.2f
                                drawLine(
                                    color = accent.copy(alpha = 0.35f + 0.65f * value),
                                    start = Offset(cx + cos(rad) * radius, cy + sin(rad) * radius),
                                    end = Offset(cx + cos(rad) * (radius + len), cy + sin(rad) * (radius + len)),
                                    strokeWidth = 3f,
                                )
                            }
                            val pulse = (live.levelDbFs ?: -60f).coerceIn(-60f, 0f) + 60f
                            drawCircle(accent.copy(alpha = 0.75f), 14f + pulse / 60f * 14f, Offset(cx, cy))
                        }
                        VisualizerMode.PARTICLES -> {
                            val energy = live.bins.average().toFloat().coerceIn(0f, 1f)
                            if (Random.nextFloat() < energy * 1.6f) {
                                particles.add(
                                    Particle(
                                        x = w / 2 + Random.nextFloat() * 20f - 10f,
                                        y = h / 2 + Random.nextFloat() * 20f - 10f,
                                        vx = (Random.nextFloat() - 0.5f) * 9f * (0.4f + energy),
                                        vy = (Random.nextFloat() - 0.5f) * 9f * (0.4f + energy),
                                        radius = 2f + Random.nextFloat() * 5f,
                                        alpha = 0.85f,
                                    ),
                                )
                            }
                            if (particles.size > 160) repeat(particles.size - 160) { particles.removeAt(0) }
                            val iterator = particles.iterator()
                            while (iterator.hasNext()) {
                                val p = iterator.next()
                                p.x += p.vx; p.y += p.vy; p.alpha -= 0.012f
                                if (p.alpha <= 0f || p.x < 0f || p.x > w || p.y < 0f || p.y > h) iterator.remove()
                                else drawCircle(accent.copy(alpha = p.alpha), p.radius, Offset(p.x, p.y))
                            }
                            drawCircle(accent.copy(alpha = 0.15f + energy * 0.4f), 10f + energy * 20f, Offset(w / 2, h / 2))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Source: ${live.source}${if (live.fresh) " · LIVE" else " · waiting for music"}  ·  " +
                        "Level: ${live.levelDbFs?.let { String.format(java.util.Locale.US, "%.1f", it) + " dBFS" } ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                )
            }
        }
    }
}
