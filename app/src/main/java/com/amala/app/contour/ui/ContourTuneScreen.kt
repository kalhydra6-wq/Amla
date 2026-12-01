package com.amala.app.contour.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.awaitPointerEventScope
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqChainMath
import com.amala.app.viewmodel.MainViewModel
import io.github.chronosauros.contour.core.Band
import io.github.chronosauros.contour.core.Dsp
import io.github.chronosauros.contour.core.FilterType
import io.github.chronosauros.contour.core.ShelfForm
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Contour-style Tune screen adapted to Amla's advanced EQ. Gains, frequencies
 * and Q come from the profile and pass through EqChainMath before the effects.
 */
@Composable
fun ContourTuneScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    ContourTheme(dark = true) {
        val c = pal
        val count = if (ui.profile.advancedBandCount == 31) 31 else 10
        var selected by remember(count) { mutableIntStateOf(0) }
        val frequencies = remember(ui.profile.advancedFrequencies, count) {
            AdvancedEq.frequencies(ui.profile, count)
        }
        val qValues = remember(ui.profile.advancedQ, count) {
            AdvancedEq.qValues(ui.profile, count)
        }
        val gains = remember(ui.profile.advancedGains, count) {
            val raw = ui.profile.advancedGains
            FloatArray(count) { i -> raw.getOrNull(i)?.toFloat()?.div(100f) ?: 0f }
        }
        val finalEq = remember(ui.profile, ui.maxTotalBoostDb, count) {
            EqChainMath.effective(
                ui.profile.copy(eqMode = AdvancedEq.ADVANCED, advancedBandCount = count),
                count,
                true,
                -15f,
                15f,
                ui.maxTotalBoostDb,
            )
        }
        val bands = remember(frequencies, gains, count) {
            List(count) { i ->
                Band(
                    id = "band-$i",
                    type = FilterType.PEAK,
                    freqHz = frequencies[i].toDouble(),
                    gainDb = finalEq.bandsDb.getOrNull(i)?.toDouble() ?: gains[i].toDouble(),
                    q = qValues[i].toDouble(),
                    enabled = true,
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Grid.SIDE, vertical = Grid.SIDE),
            verticalArrangement = Arrangement.spacedBy(Grid.GAP),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.contour_tune_title), style = Type.screenTitle, color = c.text)
                    Text(stringResource(R.string.contour_tune_info), style = Type.sub, color = c.textDim)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Grid.GAP)) {
                FilterChip(
                    selected = count == 10,
                    onClick = { viewModel.setAdvancedBandCount(10) },
                    label = { Text(stringResource(R.string.contour_bands_10), style = Type.segment) },
                )
                FilterChip(
                    selected = count == 31,
                    onClick = { viewModel.setAdvancedBandCount(31) },
                    label = { Text(stringResource(R.string.contour_bands_31), style = Type.segment) },
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .lift(RoundedCornerShape(Radii.L))
                    .clip(RoundedCornerShape(Radii.L))
                    .background(c.surface),
            ) {
                ResponseCurve(
                    bands = bands,
                    selected = selected,
                    onSelect = { selected = it },
                    onNodeChange = { index, freq, gainDb ->
                        viewModel.setAdvancedFrequency(index, freq)
                        viewModel.setAdvancedGain(index, (gainDb * 100f).toInt())
                    },
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .lift(RoundedCornerShape(Radii.L))
                    .clip(RoundedCornerShape(Radii.L))
                    .background(c.track)
                    .sink(RoundedCornerShape(Radii.L))
                    .padding(Grid.INSET),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                bands.forEachIndexed { index, _ ->
                    Box(
                        Modifier
                            .size(46.dp, 44.dp)
                            .clip(RoundedCornerShape(Radii.S))
                            .background(if (index == selected) c.accent else c.surface2)
                            .then(if (index == selected) Modifier else Modifier.clickable { selected = index }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            style = Type.node,
                            color = if (index == selected) c.onAccent else c.textDim,
                        )
                    }
                }
            }

            CardBlock {
                Text(stringResource(R.string.contour_band, selected + 1), style = Type.rowName, color = c.text)
                Text(
                    "${stringResource(R.string.contour_freq)} ${freqLabel(frequencies[selected])}",
                    style = Type.label,
                    color = c.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${stringResource(R.string.contour_gain)} ${gainLabel(gains[selected])}",
                    style = Type.value,
                    color = c.text,
                )
                Slider(
                    value = gains[selected].coerceIn(-15f, 15f),
                    valueRange = -15f..15f,
                    onValueChange = { viewModel.setAdvancedGain(selected, (it * 100f).toInt()) },
                )
                Text(
                    "${stringResource(R.string.contour_q)} ${String.format(java.util.Locale.US, "%.2f", qValues[selected])}",
                    style = Type.label,
                    color = c.textDim,
                )
                Slider(
                    value = qValues[selected],
                    valueRange = 0.1f..10f,
                    onValueChange = { viewModel.setAdvancedQ(selected, it) },
                )
                Text(stringResource(R.string.contour_gain_hint), style = Type.sub, color = c.textMute)
            }

            CardBlock {
                Text(stringResource(R.string.contour_preamp), style = Type.rowName, color = c.text)
                Text("${(finalEq.preampDb * 100).toInt() / 100f} dB", style = Type.value, color = c.text)
                Slider(
                    value = finalEq.preampDb,
                    valueRange = -12f..6f,
                    onValueChange = { viewModel.setPreamp((it * 100f).toInt()) },
                )
            }

            Text(
                stringResource(
                    R.string.contour_total_boost,
                    String.format(java.util.Locale.US, "%.1f", finalEq.totalBoostDb),
                    String.format(java.util.Locale.US, "%.1f", ui.maxTotalBoostDb),
                ),
                style = Type.label,
                color = if (finalEq.capped) c.accent else c.textDim,
            )
        }
    }
}

@Composable
private fun CardBlock(content: @Composable () -> Unit) {
    val c = pal
    Column(
        Modifier
            .fillMaxWidth()
            .lift(RoundedCornerShape(Radii.L))
            .clip(RoundedCornerShape(Radii.L))
            .background(c.surface2)
            .padding(Grid.TEXT),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
    }
}

@Composable
private fun ResponseCurve(
    bands: List<Band>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onNodeChange: (Int, Float, Float) -> Unit,
) {
    val c = pal
    val curve = remember { DoubleArray(Dsp.DISPLAY_POINTS) }
    val path = remember { Path() }
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(bands, selected) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent()
                        val change = down.changes.firstOrNull { it.pressed } ?: continue
                        change.consume()
                        val pad = 18.dp.toPx()
                        val hitRadius = 26.dp.toPx()
                        val hit = bands.indices.minByOrNull { i ->
                            hypot(nodeX(bands[i].freqHz, size.width.toFloat(), pad) - change.position.x,
                                nodeY(bands[i].gainDb, size.height.toFloat(), pad) - change.position.y)
                        }?.takeIf { i ->
                            hypot(nodeX(bands[i].freqHz, size.width.toFloat(), pad) - change.position.x,
                                nodeY(bands[i].gainDb, size.height.toFloat(), pad) - change.position.y) <= hitRadius
                        } ?: continue
                        onSelect(hit)
                        while (true) {
                            val event = awaitPointerEvent()
                            val move = event.changes.firstOrNull { it.pressed } ?: break
                            move.consume()
                            val freq = xToFreq(move.position.x, size.width.toFloat(), pad)
                            val gainDb = yToGain(move.position.y, size.height.toFloat(), pad)
                            onNodeChange(hit, freq, gainDb)
                        }
                    }
                }
            },
    ) {
        val pad = 18.dp.toPx()
        val w = size.width
        val h = size.height

        for (f in listOf(20.0, 100.0, 1000.0, 10000.0, 20000.0)) {
            val x = nodeX(f, w, pad)
            drawLine(c.grid, Offset(x, 0f), Offset(x, h), 1.dp.toPx())
        }
        for (g in listOf(-12.0, -6.0, 0.0, 6.0, 12.0)) {
            val y = nodeY(g, h, pad)
            drawLine(if (g == 0.0) c.track else c.grid, Offset(0f, y), Offset(w, y), 1.dp.toPx())
        }

        val response = runCatching { Dsp.responseDb(bands, ShelfForm.Q, Dsp.DISPLAY_GRID, curve) }
        if (response.isSuccess) {
            path.reset()
            val freqs = Dsp.DISPLAY_GRID.freqs
            for (i in curve.indices) {
                val x = nodeX(freqs[i], w, pad)
                val y = nodeY(curve[i], h, pad)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, c.text, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        bands.forEachIndexed { index, band ->
            val o = Offset(nodeX(band.freqHz, w, pad), nodeY(band.gainDb, h, pad))
            drawCircle(
                if (index == selected) c.accent else c.fill,
                radius = 10.dp.toPx(),
                center = o,
            )
        }
    }
}

private fun nodeX(f: Double, w: Float, pad: Float): Float =
    (pad + (w - 2 * pad) * (ln(f.coerceIn(20.0, 20_000.0) / 20.0) / ln(1000.0))).toFloat()

private fun nodeY(g: Double, h: Float, pad: Float): Float =
    (pad + (h - 2 * pad) * ((12.0 - g.coerceIn(-12.0, 12.0)) / 24.0)).toFloat()

private fun xToFreq(x: Float, w: Float, pad: Float): Float {
    val t = ((x - pad) / (w - 2 * pad)).coerceIn(0f, 1f)
    return (20.0 * Math.exp(t.toDouble() * ln(1000.0))).toFloat().coerceIn(20f, 20_000f)
}

private fun yToGain(y: Float, h: Float, pad: Float): Float {
    val t = ((y - pad) / (h - 2 * pad)).coerceIn(0f, 1f)
    return (12.0 - 24.0 * t).toFloat().coerceIn(-15f, 15f)
}

private fun freqLabel(hz: Float): String = if (hz >= 1000f) "${(hz / 1000f).toInt()} kHz" else "${hz.toInt()} Hz"

private fun gainLabel(db: Float): String =
    if (db >= 0f) "+${String.format(java.util.Locale.US, "%.1f", db)} dB"
    else "${String.format(java.util.Locale.US, "%.1f", db)} dB"
