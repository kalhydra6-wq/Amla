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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.model.AdvancedEq
import com.amala.app.model.PaCeq
import com.amala.app.viewmodel.MainViewModel
import kotlin.math.ln

/** Amla-styled PA-CEQ page: offline curves only, no download, no account. */
@Composable
fun PaCeqScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = c.primary)
                        Spacer(Modifier.padding(start = 8.dp))
                        Text(stringResource(R.string.paceq_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.paceq_info), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    InfoTitle(stringResource(R.string.paceq_graphic_title))
                    Text(stringResource(R.string.paceq_graphic_info), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    CurvePreview(points = PaCeq.graphic)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.applyPaCeq() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.paceq_load))
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    InfoTitle(stringResource(R.string.paceq_parametric_title))
                    Text(stringResource(R.string.paceq_parametric_info), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    CurvePreview(points = PaCeq.parametric)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.applyPaCeqParametric() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.paceq_load_parametric))
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    InfoTitle(stringResource(R.string.paceq_status_title))
                    val active = when {
                        ui.profile.paCeqParametric -> stringResource(R.string.paceq_active_parametric)
                        ui.profile.eqMode == AdvancedEq.ADVANCED && ui.profile.advancedGains.isNotEmpty() ->
                            stringResource(R.string.paceq_active_advanced)
                        else -> stringResource(R.string.paceq_active_none)
                    }
                    Text(active, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { viewModel.resetProfile() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.paceq_reset))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.paceq_credit), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun InfoTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CurvePreview(points: List<PaCeq.Point>) {
    val grid = MaterialTheme.colorScheme.surfaceVariant
    val line = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val pad = 8.dp.toPx()
        val w = size.width
        val h = size.height
        fun x(f: Double): Float = (pad + (w - 2 * pad) * (ln(f / 20.0) / ln(1000.0))).toFloat()
        fun y(g: Double): Float = (pad + (h - 2 * pad) * ((6.0 - g.coerceIn(-3.0, 6.0)) / 9.0)).toFloat()

        for (f in listOf(20.0, 100.0, 1000.0, 10000.0, 20000.0)) {
            drawLine(grid, Offset(x(f), 0f), Offset(x(f), h), 1.dp.toPx())
        }
        drawLine(grid, Offset(0f, y(0.0)), Offset(w, y(0.0)), 1.dp.toPx())

        var previous: Offset? = null
        for (f in 20..20000 step 100) {
            val o = Offset(x(f.toDouble()), y(PaCeq.interpolate(points, f.toFloat())))
            previous?.let { drawLine(line, it, o, strokeWidth = 2.dp.toPx()) }
            previous = o
        }
    }
}
