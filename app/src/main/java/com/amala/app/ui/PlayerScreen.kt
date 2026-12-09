package com.amala.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.amala.app.R
import com.amala.app.model.Song
import com.amala.app.viewmodel.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PlayerScreen(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    InfoLine(stringResource(R.string.player_info))
                    Text(stringResource(R.string.player_privacy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(
                            R.string.player_engine_status,
                            stringResource(
                                if (state.engineActive) R.string.player_engine_on
                                else if (state.engineAttached) R.string.player_engine_paused
                                else R.string.player_engine_off,
                            ),
                            String.format(java.util.Locale.US, "%.1f", state.gainReductionDb),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(
                            R.string.player_eq_peak,
                            String.format(java.util.Locale.US, "%.1f", state.peakBandDb),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                    InfoLine(stringResource(R.string.player_info_search))
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { viewModel.setQuery(it) },
                        label = { Text(stringResource(R.string.player_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.tab == "Songs",
                            onClick = { viewModel.setTab("Songs") },
                            label = { Text(stringResource(R.string.player_tab_songs)) },
                        )
                        FilterChip(
                            selected = state.tab == "Albums",
                            onClick = { viewModel.setTab("Albums") },
                            label = { Text(stringResource(R.string.player_tab_albums)) },
                        )
                        FilterChip(
                            selected = state.tab == "Artists",
                            onClick = { viewModel.setTab("Artists") },
                            label = { Text(stringResource(R.string.player_tab_artists)) },
                        )
                    }
                }
            }
        }

        item { PlayerControls(state, viewModel) }

        val query = state.query.trim()
        val filtered = state.songs.filter { song ->
            query.isBlank() || listOf(song.title, song.artist, song.album).any { it.contains(query, true) }
        }
        val groups: List<Pair<String, Song>> = when (state.tab) {
            "Albums" -> filtered.groupBy { it.album }.map { (name, songs) -> name to songs.first() }
            "Artists" -> filtered.groupBy { it.artist }.map { (name, songs) -> name to songs.first() }
            else -> filtered.map { it.title to it }
        }
        items(groups, key = { it.first + it.second.id }) { (label, song) ->
            Card(modifier = Modifier.fillMaxWidth(), onClick = { viewModel.play(song) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AlbumArt(song, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.padding(start = 10.dp))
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
private fun InfoLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.padding(start = 6.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun PlayerControls(state: PlayerViewModel.State, viewModel: PlayerViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            InfoLine(stringResource(R.string.player_info_controls))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(state.current, modifier = Modifier.size(52.dp))
                Spacer(Modifier.padding(start = 10.dp))
                Column(Modifier.weight(1f)) {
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = state.positionMs.coerceAtMost(state.durationMs).toFloat(),
                valueRange = 0f..(state.durationMs.takeIf { it > 0 }?.toFloat() ?: 1f),
                onValueChange = { viewModel.seek(it.toLong()) },
            )
            Text("${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { viewModel.setShuffle(!state.shuffle) }, modifier = Modifier.weight(1f)) {
                    Text(if (state.shuffle) stringResource(R.string.player_shuffle_on) else stringResource(R.string.player_shuffle))
                }
                OutlinedButton(onClick = { viewModel.previous() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.player_prev))
                }
                Button(onClick = { viewModel.togglePlay() }, modifier = Modifier.weight(1f)) {
                    Text(if (state.playing) stringResource(R.string.player_pause) else stringResource(R.string.player_play))
                }
                OutlinedButton(onClick = { viewModel.next() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.player_next))
                }
                OutlinedButton(onClick = { viewModel.cycleRepeat() }, modifier = Modifier.weight(1f)) {
                    Text(
                        when (state.repeatMode) {
                            Player.REPEAT_MODE_ONE -> stringResource(R.string.player_repeat_one)
                            Player.REPEAT_MODE_ALL -> stringResource(R.string.player_repeat_all)
                            else -> stringResource(R.string.player_repeat)
                        },
                    )
                }
            }
        }
    }
}

/** Small bounded cache so scrolling the list does not re-decode the same art. */
private object AlbumArtCache {
    private const val MAX_ENTRIES = 64
    private val cache = LinkedHashMap<String, Bitmap>()

    @Synchronized
    fun get(key: String): Bitmap? = cache[key]

    @Synchronized
    fun put(key: String, bitmap: Bitmap) {
        cache[key] = bitmap
        while (cache.size > MAX_ENTRIES) {
            cache.keys.iterator().let { iterator ->
                if (iterator.hasNext()) iterator.next()
                iterator.remove()
            }
        }
    }
}

@Composable
private fun AlbumArt(song: Song?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = song?.artworkUri
    var bitmap by remember { mutableStateOf<Bitmap?>(key?.let { AlbumArtCache.get(it) }) }
    LaunchedEffect(key) {
        val value = key
        if (value == null) {
            bitmap = null
            return@LaunchedEffect
        }
        AlbumArtCache.get(value)?.let { bitmap = it } ?: run {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(value)
                    if (Build.VERSION.SDK_INT >= 28) {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                }.getOrNull()
            }
            if (decoded != null) AlbumArtCache.put(value, decoded)
            bitmap = decoded
        }
    }
    val art = bitmap
    if (art != null) {
        Image(
            bitmap = art.asImageBitmap(),
            contentDescription = stringResource(R.string.player_album_art),
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Card(modifier = modifier) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun MiniPlayer(state: PlayerViewModel.Mini, onOpen: () -> Unit) {
    val current = state.current ?: return
    Card(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(current, modifier = Modifier.size(36.dp))
            Spacer(Modifier.padding(start = 8.dp))
            Column(Modifier.weight(1f)) {
                Text(current.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(current.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(stringResource(if (state.playing) R.string.player_playing else R.string.player_paused))
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}
