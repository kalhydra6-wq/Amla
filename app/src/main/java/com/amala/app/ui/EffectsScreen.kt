package com.amala.app.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.model.ReverbPreset
import com.amala.app.viewmodel.MainViewModel

/** Dedicated Bass Booster & Sound Effects controls wired to real Android audio effects. */
@Composable
fun EffectsScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val profile = ui.profile

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Bass & sound effects", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "All effects are clamped to safe Android ranges. The combined boost cap (${ui.maxTotalBoostDb.toInt()} dB) " +
                "and limiter protect against distortion. Effects apply to the active audio device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Native music DSP engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Real-time stereo PCM processing: 3-band Linkwitz-Riley crossover, dynamic bass & punch, " +
                        "vocal presence, mid/side separation, treble detail, multiband compression and peak limiting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.amala.app.model.MusicDspMode.entries.forEach { mode ->
                        androidx.compose.material3.FilterChip(
                            selected = ui.dspMode == mode,
                            onClick = { viewModel.setDspMode(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Text(
                    ui.dspMode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text("Enhancement strength: ${(ui.dspStrength * 100).toInt()}%")
                Slider(
                    value = ui.dspStrength,
                    valueRange = 0f..1f,
                    onValueChange = { viewModel.setDspStrength(it) },
                )
                Text(
                    "Latency: ${ui.dspLatencyFrames} frames (zero added delay) · applies to Amla Player local music. " +
                        "Other apps cannot expose raw PCM on non-root Android; Global mode uses Android's standard audio effects.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        EffectSliderCard(
            title = "Bass booster",
            supported = ui.bassBoostSupported,
            value = profile.bassBoost,
            range = 0f..1_000f,
            onValue = { viewModel.setBassBoost(it.toInt()) },
            caption = "Android BassBoost · 0–100% safe strength",
        )
        EffectSliderCard(
            title = "Virtualizer / surround",
            supported = ui.virtualizerSupported,
            value = profile.virtualizer,
            range = 0f..1_000f,
            onValue = { viewModel.setVirtualizer(it.toInt()) },
            caption = "Android Virtualizer stereo widening",
        )
        EffectSliderCard(
            title = "Loudness enhancement",
            supported = ui.loudnessSupported,
            value = profile.loudness,
            range = 0f..1_000f,
            onValue = { viewModel.setLoudness(it.toInt()) },
            caption = "LoudnessEnhancer · up to +20 dB, paired with auto preamp",
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Reverb", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (!ui.reverbSupported) {
                    Text(
                        "Reverb is not supported by this device's audio effect framework.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        "Room: ${ReverbPreset.fromIndex(profile.reverb).label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Slider(
                        value = profile.reverb.toFloat(),
                        valueRange = 0f..(ReverbPreset.entries.size - 1).toFloat(),
                        steps = ReverbPreset.entries.size - 2,
                        onValueChange = { viewModel.setReverb(it.toInt()) },
                    )
                    if (ui.customReverbSupported && profile.reverb >= ReverbPreset.STUDIO.ordinal) {
                        Text("Custom room intensity: ${profile.reverbIntensity}%")
                        Slider(
                            value = profile.reverbIntensity.toFloat(),
                            valueRange = 0f..100f,
                            onValueChange = { viewModel.setReverbIntensity(it.toInt()) },
                        )
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Safety limiter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Switch(
                        checked = profile.limiterEnabled,
                        onCheckedChange = { viewModel.setLimiterEnabled(it) },
                    )
                }
                Text(
                    if (ui.limiterSupported) {
                        "Threshold -3 to -12 dB, ratio 6:1 to 20:1. Amla Player's native limiter is always on."
                    } else {
                        "DynamicsProcessing limiter is not available on this device; native Player limiter still protects playback."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.limiterSupported) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                if (ui.limiterSupported && profile.limiterEnabled) {
                    Slider(
                        value = profile.limiterStrength.toFloat(),
                        valueRange = 0f..1_000f,
                        onValueChange = { viewModel.setLimiterStrength(it.toInt()) },
                    )
                    Text("Strength: ${profile.limiterStrength * 100 / 1_000}%")
                }
            }
        }
    }
}

@Composable
private fun EffectSliderCard(
    title: String,
    supported: Boolean,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    onValue: (Float) -> Unit,
    caption: String,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!supported) {
                Text(
                    "Not supported on this phone/Android version — the control is disabled instead of faking an effect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(4.dp))
                Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("${value * 100 / 1_000}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Slider(value = value.toFloat(), valueRange = range, onValueChange = onValue)
                Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
