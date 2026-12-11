package com.amala.app.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.amala.app.data.MusicRepository
import com.amala.app.model.Song
import com.amala.app.player.AmlaPlayerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    /** Tiny state for the always-visible mini player. Position ticks never touch this. */
    data class Mini(val current: Song?, val playing: Boolean)

    data class State(
        val songs: List<Song> = emptyList(),
        val query: String = "",
        val tab: String = "Songs",
        val current: Song? = null,
        val playing: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val shuffle: Boolean = false,
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
        val hasPermission: Boolean = false,
        val engineActive: Boolean = false,
        val engineAttached: Boolean = false,
        val gainReductionDb: Float = 0f,
        val peakBandDb: Float = 0f,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** AmlaApp collects only this, so a 500 ms seek tick never recomposes other tabs. */
    val miniState: StateFlow<Mini> = _state
        .map { Mini(it.current, it.playing) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Mini(null, false))

    private var mediaItems: List<MediaItem> = emptyList()
    private var controller: MediaController? = null
    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(playing = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY && controller?.isPlaying == true) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(playing = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.toLongOrNull()
            _state.update { it.copy(current = it.songs.firstOrNull { song -> song.id == id }) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffle = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }
    }

    fun hasPermission(): Boolean {
        val granted = if (android.os.Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.READ_MEDIA_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
        _state.update { it.copy(hasPermission = granted) }
        return granted
    }

    fun connect() {
        com.amala.app.CrashLogger.log("player_connect start")
        if (controller != null) return
        val token = SessionToken(
            getApplication(),
            ComponentName(getApplication(), AmlaPlayerService::class.java),
        )
        val future = MediaController.Builder(getApplication(), token).buildAsync()
        future.addListener({
            runCatching {
                controller = future.get()
                com.amala.app.CrashLogger.log("player_connect ok")
                controller?.addListener(listener)
                controller?.let { player ->
                    _state.update {
                        it.copy(
                            shuffle = player.shuffleModeEnabled,
                            repeatMode = player.repeatMode,
                            playing = player.isPlaying,
                        )
                    }
                }
            }
        }, { it.run() })
    }

    fun load() {
        if (!hasPermission()) return
        viewModelScope.launch {
            // MediaStore scan + MediaItem building must never run on the UI thread.
            val songs = withContext(Dispatchers.IO) { MusicRepository.scan(getApplication()) }
            mediaItems = withContext(Dispatchers.Default) {
                songs.map { item ->
                    MediaItem.Builder()
                        .setUri(item.mediaUri)
                        .setMediaId(item.id.toString())
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(item.title)
                                .setArtist(item.artist)
                                .setAlbumTitle(item.album)
                                .build(),
                        )
                        .build()
                }
            }
            _state.update { it.copy(songs = songs) }
            com.amala.app.CrashLogger.log("music_scan count=${songs.size}")
        }
    }

    fun setTab(tab: String) {
        _state.update { it.copy(tab = tab) }
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun play(song: Song) {
        val player = controller ?: return
        val index = _state.value.songs.indexOfFirst { it.id == song.id }
        if (index < 0) return
        val items = if (mediaItems.size == _state.value.songs.size) {
            mediaItems
        } else {
            _state.value.songs.map { item ->
                MediaItem.Builder()
                    .setUri(item.mediaUri)
                    .setMediaId(item.id.toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.artist)
                            .setAlbumTitle(item.album)
                            .build(),
                    )
                    .build()
            }.also { mediaItems = it }
        }
        player.setMediaItems(items, index, 0L)
        player.prepare()
        player.play()
        _state.update { it.copy(current = song) }
    }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun seek(ms: Long) {
        controller?.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun setShuffle(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
    }

    fun cycleRepeat() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun tickPosition() {
        controller?.let { player ->
            _state.update {
                it.copy(
                    positionMs = player.currentPosition,
                    durationMs = player.duration.takeIf { d -> d > 0 } ?: 0L,
                    engineActive = com.amala.app.player.AmlaEngineBridge.isActive(),
                    engineAttached = com.amala.app.player.AmlaEngineBridge.isAttached(),
                    gainReductionDb = com.amala.app.player.AmlaEngineBridge.gainReductionDb(),
                    peakBandDb = com.amala.app.player.AmlaEngineBridge.peakBandDb(),
                )
            }
        }
    }

    fun clearMessage() {
        _uiMessage()
    }

    private fun _uiMessage() {
        _state.update { it.copy(message = null) }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
