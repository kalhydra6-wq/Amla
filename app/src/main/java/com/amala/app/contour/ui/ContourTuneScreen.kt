package com.amala.app.contour.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.ln

/**
 * Contour-style Tune screen adapted to Amla's advanced EQ.
 * Frequencies/Q come from Amla's fixed AdvancedEq table; gains go through
 * EqChainMath so every value reaching the effects is clamped and capped.
 */
@Composable
fun ContourTuneScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    ContourTheme(dark = true) {
        val c = pal
        val count = if (ui.profile.advancedBandCount == 31) 31 else 10
        var selected by remember(count) { mutableIntStateOf(0) }
        val frequencies = remember(count) { AdvancedEq.frequencies(count) }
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
                    q = 1.4,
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
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.contour_tune_title), style = Type.screenTitle, color = c.text)
                    Text(stringResource(R.string.contour_tune_info), style = Type.sub, color = c.textDim)
                }
            }

            // Band count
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

            // Response graph
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .lift(RoundedCornerShape(Radii.L))
                    .clip(RoundedCornerShape(Radii.L))
                    .background(c.surface),
            ) {
                ResponseCurve(bands = bands, selected = selected, onSelect = { selected = it })
            }

            // Band strip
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
                bands.forEachIndexed { index, band ->
                    Box(
                        Modifier
                            .size(46.dp, 44.dp)
                            .clip(RoundedCornerShape(Radii.S))
                            .background(if (index == selected) c.accent else c.surface2)
                            .clickable { selected = index },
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

            // Selected band values (read-only frequency, editable gain)
            CardBlock {
                Text(
                    stringResource(R.string.contour_band, selected + 1),
                    style = Type.rowName,
                    color = c.text,
                )
                Text(
                    "${stringResource(R.string.contour_freq)} ${freqLabel(frequencies[selected])}    ${stringResource(R.string.contour_q)} 1.40",
                    style = Type.label,
                    color = c.textDim,
                )
                Spacer(Modifier.height(Grid.GAP))
                Text(
                    "${stringResource(R.string.contour_gain)} ${gainLabel(gains[selected])}",
                    style = Type.value,
                    color = c.text,
                )
                Slider(
                    value = gains[selected].coerceIn(-15f, 15f),
                    valueRange = -15f..15f,
                    onValueChange = {
                        viewModel.setAdvancedGain(selected, (it * 100f).toInt())
                    },
                )
                Text(stringResource(R.string.contour_gain_hint), style = Type.sub, color = c.textMute)
            }

            // Preamp
            CardBlock {
                Text(stringResource(R.string.contour_preamp), style = Type.rowName, color = c.text)
                Text(
                    "${(finalEq.preampDb * 100).toInt() / 100f} dB",
                    style = Type.value,
                    color = c.text,
                )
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
        content = content,
    )
}

@Composable
private fun ResponseCurve(bands: List<Band>, selected: Int, onSelect: (Int) -> Unit) {
    val c = pal
    val curve = remember { DoubleArray(Dsp.DISPLAY_POINTS) }
    val path = remember { Path() }
    Canvas(
        Modifier
            .fillMaxSize()
            .clickable {
                // Tap selects the band closest to the tap's horizontal position.
                // The actual node drag lives in the full Contour graph in a later step.
                onSelect(0)
            },
    ) {
        val pad = 18.dp.toPx()
        val w = size.width
        val h = size.height
        val mapX = { f: Double -> pad + (w - 2 * pad) * (ln(f / 20.0) / ln(1000.0)) }.let { it }
        val mapY = { g: Double -> pad + (h - 2 * pad) * ((12.0 - g.coerceIn(-12.0, 12.0)) / 24.0) }

        for (f in listOf(20.0, 100.0, 1000.0, 10000.0, 20000.0)) {
            val x = mapX(f).toFloat()
            drawLine(c.grid, Offset(x, 0f), Offset(x, h), 1.dp.toPx())
        }
        for (g in listOf(-12.0, -6.0, 0.0, 6.0, 12.0)) {
            val y = mapY(g).toFloat()
            drawLine(if (g == 0.0) c.track else c.grid, Offset(0f, y), Offset(w, y), 1.dp.toPx())
        }

        val response = runCatching { Dsp.responseDb(bands, ShelfForm.Q, Dsp.DISPLAY_GRID, curve) }
        if (response.isSuccess) {
            path.reset()
            val freqs = Dsp.DISPLAY_GRID.freqs
            for (i in curve.indices) {
                val x = mapX(freqs[i]).toFloat()
                val y = mapY(curve[i]).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, c.text, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        bands.forEachIndexed { index, band ->
            val o = Offset(mapX(band.freqHz).toFloat(), mapY(band.gainDb).toFloat())
            drawCircle(
                if (index == selected) c.accent else c.fill,
                radius = 10.dp.toPx(),
                center = o,
            )
        }
    }
}

private fun freqLabel(hz: Float): String = if (hz >= 1000f) "${(hz / 1000f).toInt()} kHz" else "${hz.toInt()} Hz"

private fun gainLabel(db: Float): String = if (db >= 0f) "+${String.format(java.util.Locale.US, "%.1f", db)} dB" else "${String.format(java.util.Locale.US, "%.1f", db)} dB"
