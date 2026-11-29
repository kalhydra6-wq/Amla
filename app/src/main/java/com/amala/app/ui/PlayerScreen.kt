package com.amala.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.amala.app.R
import com.amala.app.model.Song
import com.amala.app.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.load()
    }

    LaunchedEffect(Unit) {
        viewModel.connect()
        viewModel.hasPermission()
        viewModel.load()
        while (true) {
            viewModel.tickPosition()
            delay(500)
        }
    }
    DisposableEffect(Unit) {
        onDispose { }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.padding(start = 8.dp))
                        Text(stringResource(R.string.player_info), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.player_privacy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!state.hasPermission) {
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { launcher.launch(permission) }) {
                            Text(stringResource(R.string.player_permission))
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { viewModel.setQuery(it) },
                        label = { Text(stringResource(R.string.player_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Songs", "Albums", "Artists").forEach { tab ->
                            FilterChip(
                                selected = state.tab == tab,
                                onClick = { viewModel.setTab(tab) },
                                label = { Text(tab) },
                            )
                        }
                    }
                }
            }
        }

        item { PlayerControls(state, viewModel) }

        val query = state.query.trim()
        val filtered = state.songs.filter { song ->
            query.isBlank() || listOf(song.title, song.artist, song.album).any { it.contains(query, true) }
        }
        val groups = when (state.tab) {
            "Albums" -> filtered.groupBy { it.album }.map { it.key to it.value.first() }
            "Artists" -> filtered.groupBy { it.artist }.map { it.key to it.value.first() }
            else -> filtered.map { it.title to it }
        }
        items(groups, key = { it.first + it.second.id }) { (label, song) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.play(song) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${song.artist} · ${song.album}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerControls(state: PlayerViewModel.State, viewModel: PlayerViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                state.current?.title ?: stringResource(R.string.player_nothing_playing),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                state.current?.artist ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = state.positionMs.coerceAtMost(state.durationMs).toFloat(),
                valueRange = 0f..(state.durationMs.takeIf { it > 0 }?.toFloat() ?: 1f),
                onValueChange = { viewModel.seek(it.toLong()) },
            )
            val position = formatTime(state.positionMs)
            val duration = formatTime(state.durationMs)
            Text("$position / $duration", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.setShuffle(!state.shuffle) }, modifier = Modifier.weight(1f)) {
                    Text(if (state.shuffle) "Shuffle ON" else "Shuffle")
                }
                OutlinedButton(onClick = { viewModel.previous() }, modifier = Modifier.weight(1f)) {
                    Text("Prev")
                }
                Button(onClick = { viewModel.togglePlay() }, modifier = Modifier.weight(1f)) {
                    Text(if (state.playing) "Pause" else "Play")
                }
                OutlinedButton(onClick = { viewModel.next() }, modifier = Modifier.weight(1f)) {
                    Text("Next")
                }
                OutlinedButton(onClick = { viewModel.cycleRepeat() }, modifier = Modifier.weight(1f)) {
                    Text(
                        when (state.repeatMode) {
                            Player.REPEAT_MODE_ONE -> "Repeat 1"
                            Player.REPEAT_MODE_ALL -> "Repeat all"
                            else -> "Repeat"
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayer(state: PlayerViewModel.State, onOpen: () -> Unit) {
    val current = state.current ?: return
    Card(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(current.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(current.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(if (state.playing) "▶" else "❚❚")
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}
