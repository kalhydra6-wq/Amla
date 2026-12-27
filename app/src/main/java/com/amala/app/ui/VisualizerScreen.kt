package com.amala.app.ui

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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

private data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var alpha: Float,
)

/** Live audio visualizer driven by Android's real Visualizer/FFT capture (never simulated). */
@Composable
fun VisualizerScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val spectrum by SpectrumAnalyzer.state.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(VisualizerMode.BARS) }
    var running by remember { mutableStateOf(false) }
    var startMessage by remember { mutableStateOf("") }
    val particles = remember { mutableStateListOf<Particle>() }

    LaunchedEffect(running) {
        if (running) {
            SpectrumAnalyzer.setAudioActive(true, "visualizer")
            val ok = SpectrumAnalyzer.start()
            startMessage = if (ok) {
                "Listening to live device audio"
            } else {
                "Visualizer unavailable on this device: ${SpectrumAnalyzer.diagnostics(true).reason}"
            }
        } else {
            SpectrumAnalyzer.stop()
            SpectrumAnalyzer.setAudioActive(false, "idle")
            startMessage = "Visualizer paused"
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            SpectrumAnalyzer.stop()
            SpectrumAnalyzer.setAudioActive(false, "idle")
        }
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
            "Uses Android's audio Visualizer API on the global output mix. No audio is recorded or stored.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VisualizerMode.entries.forEach { item ->
                FilterChip(
                    selected = mode == item,
                    onClick = { mode = item },
                    label = { Text(item.label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Button(onClick = { running = !running }) {
                Text(if (running) "Stop visualizer" else "Start visualizer")
            }
            androidx.compose.material3.OutlinedButton(onClick = {
                SpectrumAnalyzer.recreate()
            }) {
                Text("Refresh source")
            }
        }
        Text(
            startMessage.ifBlank { spectrum.status },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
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
                            val samples = spectrum.waveform
                            if (samples.isNotEmpty()) {
                                val step = (samples.size / w.coerceAtLeast(1f)).coerceAtLeast(1f)
                                var prevY = h / 2
                                var x = 0f
                                var i = 0
                                while (i < samples.size && x < w) {
                                    val v = (samples[i].toInt().coerceIn(-128, 127)) / 128f
                                    val y = h / 2 + v * (h * 0.44f)
                                    drawLine(accent, Offset(x, prevY), Offset(x + step, y), 2.5f)
                                    prevY = y
                                    x += step
                                    i += step.toInt().coerceAtLeast(1)
                                }
                            }
                        }
                        VisualizerMode.BARS -> {
                            val bins = spectrum.bins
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
                            val bins = spectrum.bins
                            drawCircle(accent.copy(alpha = 0.12f), radius * 1.55f, Offset(cx, cy))
                            drawCircle(
                                accent.copy(alpha = 0.55f),
                                radius * 1.12f,
                                Offset(cx, cy),
                                style = Stroke(2f),
                            )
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
                            val pulse = (spectrum.levelDbFs ?: -60f).coerceIn(-60f, 0f) + 60f
                            drawCircle(accent.copy(alpha = 0.75f), 14f + pulse / 60f * 14f, Offset(cx, cy))
                        }
                        VisualizerMode.PARTICLES -> {
                            val energy = spectrum.bins.average().toFloat().coerceIn(0f, 1f)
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
                            if (particles.size > 160) {
                                repeat(particles.size - 160) { particles.removeAt(0) }
                            }
                            val iterator = particles.iterator()
                            while (iterator.hasNext()) {
                                val p = iterator.next()
                                p.x += p.vx
                                p.y += p.vy
                                p.alpha -= 0.012f
                                if (p.alpha <= 0f || p.x < 0f || p.x > w || p.y < 0f || p.y > h) {
                                    iterator.remove()
                                } else {
                                    drawCircle(
                                        accent.copy(alpha = p.alpha),
                                        p.radius,
                                        Offset(p.x, p.y),
                                    )
                                }
                            }
                            drawCircle(accent.copy(alpha = 0.15f + energy * 0.4f), 10f + energy * 20f, Offset(w / 2, h / 2))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Level: ${spectrum.levelDbFs?.let { String.format(java.util.Locale.US, "%.1f", it) + " dBFS" } ?: "—"}  ·  " +
                        "Source: ${spectrum.sampleRateHz?.let { "${it / 1_000} kHz" } ?: "waiting"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                )
            }
        }
        Text(
            "Visual refresh follows the audio capture rate to limit battery use. " +
                "Some manufacturers restrict Visualizer(0); if unavailable, Amla shows the exact reason above.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
