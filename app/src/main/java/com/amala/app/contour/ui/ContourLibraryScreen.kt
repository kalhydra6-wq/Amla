package com.amala.app.contour.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amala.app.R
import com.amala.app.contour.ui.kit.ProfileIcons
import com.amala.app.model.GearEqType
import com.amala.app.viewmodel.MainViewModel

/** Contour-style Library, backed by Amla's saved per-device EQ profiles. */
@Composable
fun ContourLibraryScreen(viewModel: MainViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    ContourTheme(dark = true) {
        val c = pal
        LazyColumn(
            Modifier.fillMaxSize().background(c.bg),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Grid.SIDE),
            verticalArrangement = Arrangement.spacedBy(Grid.GAP),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.contour_library_title), style = Type.screenTitle, color = c.text)
                        Text(stringResource(R.string.contour_library_info), style = Type.sub, color = c.textDim)
                    }
                }
            }

            if (ui.storedProfiles.isEmpty()) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .lift(RoundedCornerShape(Radii.L))
                            .clip(RoundedCornerShape(Radii.L))
                            .background(c.surface)
                            .padding(Grid.TEXT),
                    ) {
                        Text(stringResource(R.string.contour_library_empty), style = Type.rowName, color = c.text)
                        Text(stringResource(R.string.contour_library_empty_info), style = Type.label, color = c.textDim)
                    }
                }
            }

            items(ui.storedProfiles, key = { it.first }) { (deviceId, profile) ->
                val deviceName = ui.devices.firstOrNull { it.id == deviceId }?.displayName
                    ?: deviceId.substringAfter(':').replace('_', ' ')
                val iconName = when (GearEqType.fromKey(profile.gearType)) {
                    GearEqType.IEM, GearEqType.EARBUDS, GearEqType.TWS -> "in-ear"
                    GearEqType.SPEAKER, GearEqType.SMALL_BT_SPEAKER, GearEqType.LARGE_SPEAKER -> "speaker"
                    GearEqType.PHONE_SPEAKER -> "phone"
                    else -> "headphones"
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .lift(RoundedCornerShape(Radii.L))
                        .clip(RoundedCornerShape(Radii.L))
                        .background(c.surface)
                        .sink(RoundedCornerShape(Radii.L))
                        .padding(Grid.TEXT),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = ProfileIcons.of(iconName),
                            contentDescription = stringResource(ProfileIcons.descriptionRes(iconName)),
                            tint = c.text,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            deviceName,
                            style = Type.rowName,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${profile.preset.label} · ${GearEqType.fromKey(profile.gearType).name} · ${profile.bands.size} bands",
                        style = Type.label,
                        color = c.textDim,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Grid.GAP),
                    ) {
                        TextButton(onClick = { viewModel.applyStoredProfile(deviceId) }) {
                            Text(stringResource(R.string.contour_library_apply), style = Type.segment, color = c.accent)
                        }
                        TextButton(onClick = { viewModel.deleteProfile(deviceId) }) {
                            Text(stringResource(R.string.contour_library_delete), style = Type.segment, color = c.textDim)
                        }
                    }
                }
            }
        }
    }
}
