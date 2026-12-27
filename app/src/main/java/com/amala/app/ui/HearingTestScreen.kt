package com.amala.app.ui

import android.os.Build
import android.text.format.DateFormat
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.audio.HearingEar
import com.amala.app.audio.HearingTonePlayer
import com.amala.app.model.HearingTest
import com.amala.app.viewmodel.MainViewModel
import java.util.Date
import java.util.Locale

private enum class HearingPhase { IDLE, RUNNING, DONE }

/** Guided informal left/right tone screening. Never changes system volume. */
@Composable
fun HearingTestScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val history by viewModel.ui.collectAsStateWithLifecycle()
    var phase by remember { mutableStateOf(HearingPhase.IDLE) }
    var earIndex by remember { mutableIntStateOf(0) }
    var freqIndex by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf("") }
    var selectedHistory by remember { mutableStateOf<HearingTest.Result?>(null) }
    val leftHeard = remember { mutableStateListOf<Boolean>() }
    val rightHeard = remember { mutableStateListOf<Boolean>() }

    DisposableEffect(Unit) {
        onDispose { HearingTonePlayer.stop() }
    }

    val ear = if (earIndex == 0) HearingEar.LEFT else HearingEar.RIGHT
    val frequency = HearingTest.FREQUENCIES_HZ.getOrNull(freqIndex)
    val shownResult = selectedHistory
        ?: history.hearingResults.firstOrNull()

    fun resetTest() {
        HearingTonePlayer.stop()
        leftHeard.clear()
        rightHeard.clear()
        earIndex = 0
        freqIndex = 0
        errorText = ""
        selectedHistory = null
        phase = HearingPhase.RUNNING
    }

    fun record(heard: Boolean) {
        if (earIndex == 0) leftHeard.add(heard) else rightHeard.add(heard)
        if (freqIndex + 1 < HearingTest.FREQUENCIES_HZ.size) {
            freqIndex++
        } else if (earIndex == 0) {
            earIndex = 1
            freqIndex = 0
        } else {
            HearingTonePlayer.stop()
            viewModel.saveHearingResult(
                HearingTest.Result(
                    atMs = System.currentTimeMillis(),
                    leftHeard = leftHeard.toList(),
                    rightHeard = rightHeard.toList(),
                ),
            )
            phase = HearingPhase.DONE
        }
    }

    fun playTone() {
        val hz = frequency ?: return
        errorText = HearingTonePlayer.play(context, hz, ear) {}.orEmpty()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Hearing screening", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Informal screening only", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "This is a simple listening check, NOT a medical hearing test or diagnosis. " +
                        "Background noise, headphone fit and your device volume can affect results. " +
                        "Amla never raises volume automatically — set a comfortable media volume before starting. " +
                        "Stop immediately if a tone feels uncomfortable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (phase == HearingPhase.IDLE || phase == HearingPhase.DONE) {
            Button(onClick = { resetTest() }, Modifier.fillMaxWidth()) {
                Text(if (phase == HearingPhase.DONE) "Repeat test" else "Start hearing test")
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Step ${freqIndex + 1 + earIndex * HearingTest.FREQUENCIES_HZ.size} of " +
                            "${HearingTest.FREQUENCIES_HZ.size * 2}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "${if (ear == HearingEar.LEFT) "Left ear" else "Right ear"} · " +
                            HearingTest.formatHz(frequency ?: 250),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Play the tone, then tell us whether you heard it. Keep the current volume steady.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { playTone() }, Modifier.weight(1f)) { Text("Play tone") }
                        OutlinedButton(onClick = {
                            HearingTonePlayer.stop()
                            phase = HearingPhase.IDLE
                        }) { Text("Stop") }
                    }
                    if (errorText.isNotBlank()) {
                        Text(errorText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { record(true) }, Modifier.weight(1f)) { Text("Yes, heard") }
                        OutlinedButton(onClick = { record(false) }, Modifier.weight(1f)) { Text("No") }
                    }
                }
            }
        }

        if (shownResult != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val stamp = DateFormat.format("dd MMM yyyy, HH:mm", Date(shownResult.atMs)).toString()
                    Text("Result · $stamp", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Left: ${shownResult.leftScore}/${HearingTest.FREQUENCIES_HZ.size} heard  ·  " +
                            "Right: ${shownResult.rightScore}/${HearingTest.FREQUENCIES_HZ.size} heard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HearingResultChart(shownResult)
                    Text(
                        "Green = heard, muted = not heard. Compare across runs in the history below.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (history.hearingResults.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Saved results", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    history.hearingResults.forEach { result ->
                        val stamp = DateFormat.format("dd MMM, HH:mm", Date(result.atMs)).toString()
                        TextButton(onClick = { selectedHistory = result }) {
                            Text("$stamp · L ${result.leftScore}/${HearingTest.FREQUENCIES_HZ.size} · R ${result.rightScore}/${HearingTest.FREQUENCIES_HZ.size}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HearingResultChart(result: HearingTest.Result) {
    val green = MaterialTheme.colorScheme.primary
    val blue = Color(0xFF38BDF8)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val count = HearingTest.FREQUENCIES_HZ.size
        val slot = size.width / count
        val rowH = size.height / 2
        for (i in 0..count) {
            val x = i * slot
            drawLine(muted.copy(alpha = 0.18f), Offset(x, 0f), Offset(x, size.height), 1f)
        }
        drawLine(muted.copy(alpha = 0.25f), Offset(0f, rowH), Offset(size.width, rowH), 1f)
        result.leftHeard.forEachIndexed { index, heard ->
            val x = index * slot + slot / 2
            drawLine(
                if (heard) green else muted.copy(alpha = 0.35f),
                Offset(x, rowH * 0.75f),
                Offset(x, rowH * 0.25f),
                8f,
            )
        }
        result.rightHeard.forEachIndexed { index, heard ->
            val x = index * slot + slot / 2
            drawLine(
                if (heard) blue else muted.copy(alpha = 0.35f),
                Offset(x, rowH * 1.75f),
                Offset(x, rowH * 1.25f),
                8f,
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        HearingTest.FREQUENCIES_HZ.forEach { hz ->
            Text(HearingTest.formatHz(hz), style = MaterialTheme.typography.labelSmall)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("● Left ear", style = MaterialTheme.typography.labelSmall, color = green)
        Text("● Right ear", style = MaterialTheme.typography.labelSmall, color = blue)
    }
}
