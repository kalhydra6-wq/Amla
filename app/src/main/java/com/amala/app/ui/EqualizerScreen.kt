package com.amala.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.amala.app.R
import com.amala.app.model.AudioSignal
import com.amala.app.model.AudioBrands
import com.amala.app.model.AdvancedEq
import com.amala.app.model.DeviceCategory
import com.amala.app.model.GearEqType
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import com.amala.app.model.ReverbPreset
import com.amala.app.model.SoundMood
import com.amala.app.model.SoundMoods
import com.amala.app.viewmodel.MainViewModel

@Composable
fun EqualizerScreen(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (ui.signalChainEnabled) {
            item { SignalChainCard(ui) }
        }
        item { DeviceCard(ui, viewModel) }
        item { MasterCard(ui, viewModel) }
        item { GearTypeCard(ui, viewModel) }
        item { MoodCard(ui, viewModel) }
        item { PresetCard(ui, viewModel) }
        item { BandsCard(ui, viewModel) }
        item { AdvancedEqCard(ui, viewModel) }
        item { ExtrasCard(ui, viewModel) }
        item { ActionsRow(ui, viewModel) }
    }
}

@Composable
private fun DeviceCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    val device = ui.selectedDevice ?: ui.activeDevice
    var showDetails by remember { mutableStateOf(false) }
    var showCopy by remember { mutableStateOf(false) }
    val hasProfile = device?.let { id -> ui.storedProfiles.any { it.first == id.id } } ?: false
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
                Text(
                    stringResource(R.string.device_info_line),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = categoryIcon(device?.category),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = device?.displayName ?: stringResource(R.string.awaaz_unknown),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = device?.let { "${it.category.displayName} · ${it.typeLabel}" }
                            ?: stringResource(R.string.awaaz_unknown),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (ui.autoApply) {
                    "Auto-detect on · your profile is applied when the output changes"
                } else {
                    "Auto-detect off · showing the last selected device"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (hasProfile) R.string.device_profile_saved else R.string.device_profile_default,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (ui.devices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Detected outputs", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ui.devices, key = { it.id }) { item ->
                        val selected = ui.selectedDevice?.id == item.id
                        val label = item.displayName
                        if (selected) {
                            Button(onClick = { viewModel.selectDevice(item) }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { viewModel.selectDevice(item) }) { Text(label) }
                        }
                    }
                }
            }

            if (device != null && (device.category == DeviceCategory.USB_DAC || device.category == DeviceCategory.BLUETOOTH)) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.device_brand_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AudioBrands.all) { brand ->
                        FilterChip(
                            selected = ui.deviceBrand == brand,
                            onClick = { viewModel.setDeviceBrand(brand) },
                            label = { Text(brand) },
                        )
                    }
                }
                Text(
                    stringResource(R.string.device_brand),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                val brand = ui.deviceBrand
                if (!brand.isNullOrBlank() && brand != "Other") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.brand_eq_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { viewModel.applyBrandEq(brand) },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) {
                        Text(stringResource(R.string.brand_eq_apply))
                    }
                }
            }

            if (device != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showDetails = !showDetails },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) { Text(stringResource(R.string.device_details)) }
                    OutlinedButton(
                        onClick = { viewModel.resetDeviceProfile(device.id) },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) { Text(stringResource(R.string.device_reset)) }
                    OutlinedButton(
                        onClick = { showCopy = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) { Text(stringResource(R.string.device_copy)) }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.deleteProfile(device.id) },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) { Text(stringResource(R.string.device_delete)) }
                    OutlinedButton(
                        onClick = { viewModel.reinitializeEffects() },
                        modifier = Modifier.weight(1f),
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                    ) { Text(stringResource(R.string.device_reinit)) }
                }
                if (showDetails) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            R.string.device_details_line,
                            AudioSignal.formatRates(device.sampleRates),
                            AudioSignal.formatCodecs(device.encodings),
                            AudioSignal.formatChannels(device.channelCounts.maxOrNull()),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (ui.activeDevice != null && ui.selectedDevice?.id != ui.activeDevice?.id) {
                    androidx.compose.material3.TextButton(
                        onClick = { viewModel.selectActiveDevice() },
                    ) {
                        Text("Back to active device")
                    }
                }
            }
        }
    }

    if (showCopy && device != null) {
        val sources = ui.storedProfiles.filter { it.first != device.id }
        AlertDialog(
            onDismissRequest = { showCopy = false },
            title = { Text(stringResource(R.string.device_copy_title)) },
            text = {
                Column {
                    if (sources.isEmpty()) {
                        Text(stringResource(R.string.device_no_source))
                    } else {
                        sources.forEach { (id, _) ->
                            TextButton(onClick = {
                                viewModel.copyProfileToDevice(id, device.id)
                                showCopy = false
                            }) {
                                Text(id.substringAfter(':').replace('_', ' '))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCopy = false }) { Text(stringResource(R.string.signal_close)) }
            },
        )
    }
}

@Composable
private fun MasterCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Global effect for all audio apps",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = ui.effectsEnabled,
                    onCheckedChange = { viewModel.setEffectsEnabled(it) },
                )
            }
            val status = ui.engineStatus
            if (status != null && (!status.ready || !status.hasControl)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = status.detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (ui.needsReinit) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.reinitializeEffects() }) {
                    Text(stringResource(R.string.reinit_effects))
                }
            }
            AnimatedVisibility(
                visible = ui.totalBoostDb > 9f,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(
                            R.string.eq_high_boost,
                            String.format(java.util.Locale.US, "%.1f", ui.totalBoostDb),
                            String.format(java.util.Locale.US, "%.1f", ui.maxTotalBoostDb),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GearTypeCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    val type = GearEqType.fromKey(ui.profile.gearType)
    val label = gearEqTypeLabel(type)
    val curve = ProfileMath.typeCurveBands(type, ui.bandCount)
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
                Text(stringResource(R.string.gear_eq_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.gear_eq_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(GearEqType.entries.toList()) { option ->
                    val optionLabel = gearEqTypeLabel(option)
                    FilterChip(
                        selected = type == option,
                        onClick = { viewModel.setGearEqType(option, optionLabel) },
                        label = { Text(optionLabel) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.gear_eq_preview), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                curve.forEach { milliDb ->
                    val db = milliDb / 100f
                    val height = (kotlin.math.abs(db) * 7f + 8f).dp
                    Spacer(
                        Modifier
                            .weight(1f)
                            .height(height)
                            .background(
                                if (db >= 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.tertiary,
                                MaterialTheme.shapes.extraSmall,
                            ),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.gear_eq_starting),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            val curveText = curve.joinToString(" ") {
                String.format(java.util.Locale.US, "%+.0f", it / 100f)
            }
            Text(
                stringResource(
                    R.string.gear_eq_values,
                    curveText,
                    String.format(java.util.Locale.US, "%+d", type.preampDb),
                ),
                style = MaterialTheme.typography.labelSmall,
            )
            val deviceForSuggestion = ui.selectedDevice ?: ui.activeDevice
            val suggested = GearEqType.suggest(deviceForSuggestion?.category)
            if (deviceForSuggestion != null && suggested != type) {
                val suggestedLabel = gearEqTypeLabel(suggested)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            R.string.gear_eq_suggested,
                            deviceForSuggestion.displayName,
                            suggestedLabel,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        viewModel.useSuggestedGearType(suggested, suggestedLabel)
                    }) {
                        Text(stringResource(R.string.gear_eq_use_suggested))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gear_eq_strength, ui.profile.typeCurveStrength),
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                stringResource(R.string.gear_eq_strength_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = ui.profile.typeCurveStrength.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { viewModel.setTypeCurveStrength(it.toInt()) },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gear_eq_preamp_switch), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.gear_eq_preamp_info),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = ui.profile.typeCurveUsePreamp,
                    onCheckedChange = { viewModel.setTypeCurveUsePreamp(it) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.gear_eq_layer),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = ui.profile.typeCurveEnabled,
                    onCheckedChange = { viewModel.setTypeCurveEnabled(it) },
                )
            }
            if (!ui.profile.typeCurveEnabled) {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.gear_eq_preview_only),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val category = ui.selectedDevice?.category ?: ui.activeDevice?.category
            if (category == DeviceCategory.USB_DAC || category == DeviceCategory.BLUETOOTH) {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.gear_eq_bypass_warning),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { viewModel.applyTypeCurve(label) },
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding,
                ) { Text(stringResource(R.string.gear_eq_apply)) }
                OutlinedButton(
                    onClick = { viewModel.applyTypeCurveAsPreset(label) },
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding,
                ) { Text(stringResource(R.string.gear_eq_as_preset)) }
                OutlinedButton(
                    onClick = { viewModel.undoTypeCurve() },
                    modifier = Modifier.weight(1f),
                    contentPadding = ButtonDefaults.TextButtonContentPadding,
                ) { Text(stringResource(R.string.gear_eq_undo)) }
            }
        }
    }
}

@Composable
private fun gearEqTypeLabel(type: GearEqType): String = when (type) {
    GearEqType.IEM -> stringResource(R.string.gear_eq_type_iem)
    GearEqType.EARBUDS -> stringResource(R.string.gear_eq_type_earbuds)
    GearEqType.TWS -> stringResource(R.string.gear_eq_type_tws)
    GearEqType.PHONE_SPEAKER -> stringResource(R.string.gear_eq_type_phone)
    GearEqType.SMALL_BT_SPEAKER -> stringResource(R.string.gear_eq_type_small_bt)
    GearEqType.LARGE_SPEAKER -> stringResource(R.string.gear_eq_type_large)
    GearEqType.OVER_EAR -> stringResource(R.string.gear_eq_type_over_ear)
    GearEqType.OTHER -> stringResource(R.string.gear_eq_type_other)
}

@Composable
private fun MoodCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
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
                Text(stringResource(R.string.mood_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.mood_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(SoundMoods.all, key = { it.key }) { mood ->
                    val label = moodLabel(mood)
                    val description = moodDescription(mood)
                    val active = ui.profile.moodKey == mood.key
                    Surface(
                        onClick = { viewModel.applyMood(mood, label) },
                        shape = MaterialTheme.shapes.medium,
                        color = Color(mood.colorHex),
                        modifier = Modifier
                            .size(width = 148.dp, height = 104.dp)
                            .then(
                                if (active) {
                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.medium)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                moodLabel(mood),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                description,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun moodLabel(mood: SoundMood): String = when (mood.key) {
    "chai_time" -> stringResource(R.string.mood_chai_time)
    "raat_drive" -> stringResource(R.string.mood_raat_drive)
    "gym_beast" -> stringResource(R.string.mood_gym_beast)
    "baarish" -> stringResource(R.string.mood_baarish)
    "padhai_focus" -> stringResource(R.string.mood_padhai_focus)
    "mehfil" -> stringResource(R.string.mood_mehfil)
    "bhajan_shanti" -> stringResource(R.string.mood_bhajan_shanti)
    "desi_dance" -> stringResource(R.string.mood_desi_dance)
    "gazal_e_sham" -> stringResource(R.string.mood_gazal_e_sham)
    "lofi_chill" -> stringResource(R.string.mood_lofi_chill)
    "cricket_match" -> stringResource(R.string.mood_cricket_match)
    "shadi_biyah" -> stringResource(R.string.mood_shadi_biyah)
    "gym_warmup" -> stringResource(R.string.mood_gym_warmup)
    "podcast_desi" -> stringResource(R.string.mood_podcast_desi)
    else -> stringResource(R.string.mood_sleep_easy)
}

@Composable
private fun moodDescription(mood: SoundMood): String = when (mood.key) {
    "chai_time" -> stringResource(R.string.mood_chai_time_desc)
    "raat_drive" -> stringResource(R.string.mood_raat_drive_desc)
    "gym_beast" -> stringResource(R.string.mood_gym_beast_desc)
    "baarish" -> stringResource(R.string.mood_baarish_desc)
    "padhai_focus" -> stringResource(R.string.mood_padhai_focus_desc)
    "mehfil" -> stringResource(R.string.mood_mehfil_desc)
    "bhajan_shanti" -> stringResource(R.string.mood_bhajan_shanti_desc)
    "desi_dance" -> stringResource(R.string.mood_desi_dance_desc)
    "gazal_e_sham" -> stringResource(R.string.mood_gazal_e_sham_desc)
    "lofi_chill" -> stringResource(R.string.mood_lofi_chill_desc)
    "cricket_match" -> stringResource(R.string.mood_cricket_match_desc)
    "shadi_biyah" -> stringResource(R.string.mood_shadi_biyah_desc)
    "gym_warmup" -> stringResource(R.string.mood_gym_warmup_desc)
    "podcast_desi" -> stringResource(R.string.mood_podcast_desi_desc)
    else -> stringResource(R.string.mood_sleep_easy_desc)
}

@Composable
private fun PresetCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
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
                Text("Sound preset", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.preset_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Preset.entries, key = { it.name }) { preset ->
                    if (ui.profile.preset == preset && !ui.profile.custom) {
                        Button(onClick = { viewModel.setPreset(preset) }) { Text(preset.label) }
                    } else {
                        OutlinedButton(onClick = { viewModel.setPreset(preset) }) { Text(preset.label) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (ui.profile.custom) {
                    "Custom curve · saved for ${ui.selectedDevice?.displayName ?: "this device"}"
                } else {
                    "${ui.profile.preset.label} preset · tuned for ${ui.selectedDevice?.category?.displayName ?: "this device"}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BandsCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Frequency bands (${ui.bandCount})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Preamp", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(62.dp))
                Slider(
                    value = ui.effectivePreamp.toFloat(),
                    valueRange = ProfileMath.MIN_PREAMP.toFloat()..ProfileMath.MAX_PREAMP.toFloat(),
                    onValueChange = { viewModel.setPreamp(it.toInt()) },
                    modifier = Modifier.weight(1f),
                    enabled = !ui.autoGainProtection,
                )
                Text(
                    text = ProfileMath.formatLevel(ui.effectivePreamp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(68.dp),
                )
            }
            if (ui.autoGainProtection) {
                Text(
                    text = "Managed automatically by Auto gain protection",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.eq_combined_curve),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            val shownBands = ui.effectiveBands.ifEmpty { ui.profile.bands }
            shownBands.forEachIndexed { index, level ->
                val frequency = ui.frequencies.getOrNull(index) ?: (index + 1) * 1000
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ProfileMath.formatFrequency(frequency),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(62.dp),
                    )
                    Slider(
                        value = level.coerceIn(ui.minLevel, ui.maxLevel).toFloat(),
                        valueRange = ui.minLevel.toFloat()..ui.maxLevel.toFloat(),
                        onValueChange = { value -> viewModel.setBand(index, value.toInt()) },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = ProfileMath.formatLevel(level),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(68.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedEqCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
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
                Text(stringResource(R.string.advanced_eq_title), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.advanced_eq_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            if (!ui.limiterSupported) {
                Text(stringResource(R.string.advanced_eq_unsupported), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = ui.profile.eqMode == AdvancedEq.SIMPLE,
                        onClick = { viewModel.setEqMode(AdvancedEq.SIMPLE) },
                        label = { Text(stringResource(R.string.advanced_eq_simple)) },
                    )
                    FilterChip(
                        selected = ui.profile.eqMode == AdvancedEq.ADVANCED,
                        onClick = { viewModel.setEqMode(AdvancedEq.ADVANCED) },
                        label = { Text(stringResource(R.string.advanced_eq_advanced)) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.applyPaCeq() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.paceq_load))
                }
                Text(
                    stringResource(R.string.paceq_credit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { viewModel.applyPaCeqParametric() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.paceq_load_parametric))
                }
                Text(
                    stringResource(R.string.paceq_parametric_info),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ui.profile.eqMode == AdvancedEq.ADVANCED) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 31).forEach { count ->
                            FilterChip(
                                selected = ui.profile.advancedBandCount == count,
                                onClick = { viewModel.setAdvancedBandCount(count) },
                                label = { Text(stringResource(if (count == 10) R.string.advanced_eq_10 else R.string.advanced_eq_31)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val freqs = AdvancedEq.frequencies(ui.profile.advancedBandCount)
                    val gains = ui.profile.advancedGains
                    freqs.forEachIndexed { index, frequency ->
                        val level = gains.getOrNull(index) ?: 0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ProfileMath.formatFrequency(frequency.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.width(62.dp),
                            )
                            Slider(
                                value = level.toFloat(),
                                valueRange = -1_500f..1_500f,
                                onValueChange = { viewModel.setAdvancedGain(index, it.toInt()) },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                ProfileMath.formatLevel(level),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(68.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtrasCard(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Sound enhancement", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            EffectSlider(
                title = "Bass boost",
                value = ui.profile.bassBoost,
                enabled = ui.bassBoostSupported,
            ) { viewModel.setBassBoost(it) }
            EffectSlider(
                title = "Surround / virtualizer",
                value = ui.profile.virtualizer,
                enabled = ui.virtualizerSupported,
            ) { viewModel.setVirtualizer(it) }
            EffectSlider(
                title = "Loudness boost",
                value = ui.profile.loudness,
                enabled = ui.loudnessSupported,
            ) { viewModel.setLoudness(it) }
            Spacer(Modifier.height(4.dp))
            Text("Reverb / room sound", style = MaterialTheme.typography.bodyMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ReverbPreset.entries) { room ->
                    val index = room.ordinal
                    if (ui.profile.reverb == index) {
                        Button(
                            onClick = { viewModel.setReverb(index) },
                            enabled = ui.reverbSupported,
                            contentPadding = ButtonDefaults.TextButtonContentPadding,
                        ) { Text(room.label) }
                    } else {
                        OutlinedButton(
                            onClick = { viewModel.setReverb(index) },
                            enabled = ui.reverbSupported,
                            contentPadding = ButtonDefaults.TextButtonContentPadding,
                        ) { Text(room.label) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.enhance_macros), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.enhance_macros_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            EffectSlider(
                title = stringResource(R.string.enhance_punch),
                value = ui.profile.macroPunch,
                enabled = true,
                max = 100f,
            ) { viewModel.setMacro("punch", it) }
            EffectSlider(
                title = stringResource(R.string.enhance_warmth),
                value = ui.profile.macroWarmth,
                enabled = true,
                max = 100f,
            ) { viewModel.setMacro("warmth", it) }
            EffectSlider(
                title = stringResource(R.string.enhance_vocal),
                value = ui.profile.macroVocal,
                enabled = true,
                max = 100f,
            ) { viewModel.setMacro("vocal", it) }
            EffectSlider(
                title = stringResource(R.string.enhance_treble),
                value = ui.profile.macroTreble,
                enabled = true,
                max = 100f,
            ) { viewModel.setMacro("treble", it) }
            TextButton(onClick = { viewModel.resetMacros() }) {
                Text(stringResource(R.string.enhance_reset_tones))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.reverb_intensity_info),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val reverbPreset = ReverbPreset.fromIndex(ui.profile.reverb)
            val intensityEnabled = reverbPreset.custom && ui.customReverbSupported
            if (!reverbPreset.custom || ui.customReverbSupported) {
                Text(
                    stringResource(R.string.reverb_intensity, ui.profile.reverbIntensity),
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = ui.profile.reverbIntensity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { viewModel.setReverbIntensity(it.toInt()) },
                    enabled = intensityEnabled,
                )
            } else {
                Text(
                    stringResource(R.string.reverb_custom_unsupported),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (ui.limiterSupported) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Limiter / anti-clipping", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Prevents boosted EQ from distorting (Android 9+)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = ui.profile.limiterEnabled,
                        onCheckedChange = { viewModel.setLimiterEnabled(it) },
                    )
                }
                AnimatedVisibility(
                    visible = ui.profile.limiterEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    EffectSlider(
                        title = "Limiter strength",
                        value = ui.profile.limiterStrength,
                        enabled = true,
                    ) { viewModel.setLimiterStrength(it) }
                }
            }

            if (!ui.bassBoostSupported || !ui.virtualizerSupported ||
                !ui.loudnessSupported || !ui.reverbSupported
            ) {
                Text(
                    text = "Some effects are not supported by this device's audio stack.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EffectSlider(
    title: String,
    value: Int,
    enabled: Boolean,
    max: Float = 1_000f,
    onValueChange: (Int) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            // Raw effect strengths are 0..1000; tone macros are already 0..100 percent.
            Text(if (max <= 100f) "$value%" else "${value / 10}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = value.toFloat().coerceIn(0f, max),
            valueRange = 0f..max,
            onValueChange = { onValueChange(it.toInt().coerceIn(0, max.toInt())) },
            enabled = enabled,
        )
    }
}

@Composable
private fun ActionsRow(ui: MainViewModel.UiState, viewModel: MainViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = { viewModel.saveCustom() },
            modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.TextButtonContentPadding,
        ) {
            Text("Save")
        }
        OutlinedButton(
            onClick = { viewModel.resetProfile() },
            modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.TextButtonContentPadding,
        ) {
            Text("Reset")
        }
        OutlinedButton(
            onClick = { viewModel.refreshDevices() },
            modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.TextButtonContentPadding,
        ) {
            Text("Rescan")
        }
        if (ui.abCompareActive) {
            Button(
                onClick = { viewModel.toggleAbCompare() },
                modifier = Modifier.weight(1f),
                contentPadding = ButtonDefaults.TextButtonContentPadding,
            ) {
                Text("A/B on")
            }
        } else {
            OutlinedButton(
                onClick = { viewModel.toggleAbCompare() },
                modifier = Modifier.weight(1f),
                contentPadding = ButtonDefaults.TextButtonContentPadding,
            ) {
                Text("A/B")
            }
        }
    }
}

private fun categoryIcon(category: DeviceCategory?): ImageVector = when (category) {
    DeviceCategory.BLUETOOTH -> Icons.Filled.Bluetooth
    DeviceCategory.WIRED -> Icons.Filled.Headphones
    DeviceCategory.SPEAKER -> Icons.Filled.VolumeUp
    else -> Icons.Filled.MusicNote
}
