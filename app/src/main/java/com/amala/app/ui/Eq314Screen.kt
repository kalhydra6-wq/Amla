package com.amala.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.audio.AmlaBackgroundController
import com.amala.app.audio.NowPlayingRepository
import com.amala.app.data.AutoEqRepository
import com.amala.app.model.AudioBrands
import com.amala.app.model.AdvancedEq
import com.amala.app.model.SpeakerEq
import com.amala.app.viewmodel.MainViewModel

/** Small launcher card for the EQ folder, kept next to Settings in the top bar. */
@Composable
fun EqFolderHomeScreen(
    viewModel: MainViewModel,
    onOpenFolder: () -> Unit,
    scrollToTopSignal: Int = 0,
    onOpenTools: (Screen) -> Unit = {},
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit, ui.eqCategory, scrollToTopSignal) {
        scrollState.scrollTo(0)
    }
    val running by AmlaBackgroundController.running.collectAsStateWithLifecycle()
    val reason by AmlaBackgroundController.reason.collectAsStateWithLifecycle()
    val nowPlaying by NowPlayingRepository.state.collectAsStateWithLifecycle()
    val entries = remember(context) { AutoEqRepository.index(context) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(entries, ui.eqCategory, query) {
        val byType = if (ui.eqCategory == "all") entries else entries.filter { it.type == ui.eqCategory }
        val q = query.trim()
        val list = if (q.isBlank()) byType else byType.filter { it.name.contains(q, true) || it.source.contains(q, true) }
        list.take(300)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                val status = if (running) {
                    val detail = if (reason == "playing music" && !nowPlaying.sourceApp.isNullOrBlank()) {
                        "playing music from ${nowPlaying.sourceApp}"
                    } else {
                        reason.ifBlank { "on" }
                    }
                    stringResource(R.string.bg_status_on, detail)
                } else {
                    stringResource(R.string.bg_status_stopped)
                }
                Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                val connected = ui.activeDevice?.displayName ?: "No audio device"
                val kind = ui.activeDevice?.let { com.amala.app.model.AudioDevices.deviceKind(it).label } ?: "—"
                Text(
                    "$connected · $kind",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Active profile: ${ui.activeProfileName.ifBlank { ui.profile.preset.label }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.setAmlaOn(!running) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (running) R.string.bg_turn_off else R.string.bg_turn_on))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow("Amla tools")
                Spacer(Modifier.height(8.dp))
                listOf(
                    "Live visualizer" to Screen.VISUALIZER,
                    "EQ presets & My presets" to Screen.PRESETS,
                    "Bass & sound effects" to Screen.EFFECTS,
                    "Device-wise EQ" to Screen.DEVICE_PROFILES,
                    "Hearing screening" to Screen.HEARING_TEST,
                    "Backup & restore" to Screen.BACKUP,
                ).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, target) ->
                            OutlinedButton(
                                onClick = { onOpenTools(target) },
                                modifier = Modifier.weight(1f),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq_folder_title))
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq_folder_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = onOpenFolder, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.eq_folder_open))
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("all", "in-ear", "over-ear", "earbud").forEach { type ->
                FilterChip(
                    selected = ui.eqCategory == type,
                    onClick = { viewModel.setEqCategory(type) },
                    label = {
                        Text(
                            stringResource(
                                when (type) {
                                    "all" -> R.string.eq314_cat_all
                                    "in-ear" -> R.string.eq314_cat_iem
                                    "over-ear" -> R.string.eq314_cat_over
                                    else -> R.string.eq314_cat_earbud
                                },
                            )
                        )
                    },
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq_folder_active, ui.eqLabel.ifBlank { stringResource(R.string.eq314_cat_all) }))
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.applyCombinedCurve() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.eq_folder_apply_all))
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.eq314_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Text(
            stringResource(R.string.eq314_count, filtered.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        AutoEqProfileList(
            items = filtered,
            selectedPath = ui.selectedAutoEqPath,
            onSelect = { viewModel.selectAutoEq(it.path) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Equalizer314-style main UI, rebuilt offline with Amla branding and no network permission. */
@Composable
fun Eq314Screen(viewModel: MainViewModel, onOpenHome: () -> Unit = {}) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val brand = ui.selectedBrand
    val speaker = ui.selectedSpeaker

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.padding(start = 8.dp))
                    Text(stringResource(R.string.eq314_title), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_library_home_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenHome, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.eq314_open_home_library))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq314_brand_title))
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_brand_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AudioBrands.all.forEach { name ->
                        FilterChip(
                            selected = brand == name,
                            onClick = { viewModel.setSelectedBrand(name) },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                if (brand != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.eq314_brand_current, brand!!),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Button(onClick = { viewModel.applyBrandEq(brand!!) }) {
                        Text(stringResource(R.string.eq314_apply_brand, brand!!))
                    }
                    if (speaker != null) {
                        Text(stringResource(R.string.eq314_combined), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq314_speaker_title))
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_speaker_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SpeakerEq.all.forEach { preset ->
                        FilterChip(
                            selected = speaker == preset.name,
                            onClick = { viewModel.setSelectedSpeaker(preset.name) },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                if (speaker != null || brand != null) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        if (speaker != null) viewModel.applySpeakerEq(speaker!!)
                        else viewModel.applyBrandEq(brand!!)
                    }) {
                        Text(
                            if (speaker != null) {
                                stringResource(R.string.eq314_apply_speaker, speaker!!)
                            } else {
                                stringResource(R.string.eq314_apply_selected)
                            },
                        )
                    }
                }
            }
        }

    }
}

@Composable
private fun DetailView(
    entry: AutoEqRepository.Entry,
    detail: AutoEqRepository.Detail?,
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val ui = viewModel.ui.collectAsStateWithLifecycle().value
    LaunchedEffect(entry.path) {
        if (detail != null) viewModel.applyAutoEq(detail)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.eq314_back))
            }
            Text(entry.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (detail == null) {
            Text(
                stringResource(R.string.eq314_no_detail),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
            return
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq314_edit_title))
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_edit_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))

                Text(stringResource(R.string.eq314_preamp, String.format(java.util.Locale.US, "%.1f", ui.profile.preamp / 100f)))
                Slider(
                    value = (ui.profile.preamp / 100f).coerceIn(-12f, 6f),
                    valueRange = -12f..6f,
                    onValueChange = { viewModel.setPreamp((it * 100f).toInt()) },
                )

                val frequencies = AdvancedEq.frequencies(10)
                frequencies.forEachIndexed { index, frequency ->
                    val level = (ui.profile.advancedGains.getOrNull(index) ?: 0) / 100f
                    Text(
                        "${ProfileMathLabel(frequency)}  ${String.format(java.util.Locale.US, "%+.1f", level)} dB",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = level.coerceIn(-15f, 15f),
                        valueRange = -15f..15f,
                        onValueChange = { viewModel.setAdvancedGain(index, (it * 100f).toInt()) },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { viewModel.applyAutoEq(detail) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.eq314_apply))
            }
            OutlinedButton(onClick = { viewModel.saveCustom(); viewModel.setMessage("Custom EQ saved") }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.eq314_save))
            }
            OutlinedButton(onClick = { viewModel.resetProfile() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.eq314_reset))
            }
        }
        Text(
            stringResource(R.string.autoeq_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun ProfileMathLabel(frequency: Float): String =
    if (frequency >= 1000f) "${String.format(java.util.Locale.US, "%.1f", frequency / 1000f)} kHz"
    else "${frequency.toInt()} Hz"

@Composable
internal fun AutoEqProfileList(
    items: List<AutoEqRepository.Entry>,
    selectedPath: String?,
    onSelect: (AutoEqRepository.Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val selected = item.path == selectedPath
            Card(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(item) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${item.type} · ${item.source} · ${item.rig}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}
