package com.amala.app.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.amala.app.MainActivity
import com.amala.app.audio.AudioController

/** Foreground media playback service for Amla Player. Global mode is untouched. */
@UnstableApi
class AmlaPlayerService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var processor: AmlaEngineProcessor? = null

    private val playbackListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            AudioController.setPlayerActive(isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            com.amala.app.CrashLogger.log("player_state=$playbackState")
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                AudioController.setPlayerActive(false)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.amala.app.CrashLogger.log("player_service_create")
        val dsp = AmlaEngineProcessor()
        processor = dsp
        AmlaEngineBridge.attach(dsp)

        val exoPlayer = ExoPlayer.Builder(this, AmlaRenderersFactory(this, dsp)).build()
        exoPlayer.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        exoPlayer.setHandleAudioBecomingNoisy(true)
        exoPlayer.addListener(playbackListener)
        player = exoPlayer

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        AudioController.setPlayerActive(false)
        session?.run {
            player?.removeListener(playbackListener)
            player?.release()
            release()
        }
        processor?.let { AmlaEngineBridge.detach(it) }
        processor?.release()
        processor = null
        player = null
        session = null
        super.onDestroy()
    }

    /** Media3 1.4.1 attaches audio processors through the audio sink, not the ExoPlayer builder. */
    private class AmlaRenderersFactory(
        context: Context,
        private val dsp: AmlaEngineProcessor,
    ) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(dsp))
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }
}
