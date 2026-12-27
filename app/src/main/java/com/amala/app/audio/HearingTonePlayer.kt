package com.amala.app.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.amala.app.model.HearingTest
import kotlin.math.sin

enum class HearingEar { LEFT, RIGHT }

/**
 * Pure sine tones for the informal hearing screening. Plays on one channel at
 * a time at a fixed comfortable amplitude and NEVER changes system volume.
 */
object HearingTonePlayer {
    private const val SAMPLE_RATE = 44_100
    private val mainHandler = Handler(Looper.getMainLooper())

    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile
    private var playing = false

    val isPlaying: Boolean get() = playing

    /** Returns null on success, or a short user-facing reason when it cannot play. */
    fun play(
        context: Context,
        frequencyHz: Int,
        ear: HearingEar,
        onFinished: () -> Unit,
    ): String? {
        stop()
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (manager.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0) {
            return "Media volume is muted — raise it manually before the test"
        }
        val frameCount = (SAMPLE_RATE * HearingTest.TONE_DURATION_MS / 1_000L).toInt()
        val pcm = ShortArray(frameCount * 2)
        val amplitude = HearingTest.TONE_AMPLITUDE * Short.MAX_VALUE
        val twoPiFreq = 2.0 * Math.PI * frequencyHz / SAMPLE_RATE
        // 15 ms fade in/out prevents clicks at tone boundaries.
        val fadeFrames = (SAMPLE_RATE * 0.015).toInt()
        for (i in 0 until frameCount) {
            val envelope = when {
                i < fadeFrames -> i.toFloat() / fadeFrames
                i > frameCount - fadeFrames -> (frameCount - i).toFloat() / fadeFrames
                else -> 1f
            }
            val sample = (sin(twoPiFreq * i) * amplitude * envelope).toInt().toShort()
            val left = if (ear == HearingEar.LEFT) sample else 0
            val right = if (ear == HearingEar.RIGHT) sample else 0
            pcm[i * 2] = left
            pcm[i * 2 + 1] = right
        }
        val audioTrack = runCatching {
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
                pcm.size * 2,
                AudioTrack.MODE_STATIC,
            )
        }.getOrNull() ?: return "Audio output is unavailable on this device"

        track = audioTrack
        playing = true
        thread = Thread {
            val started = runCatching {
                if (audioTrack.write(pcm, 0, pcm.size) < 0) return@runCatching false
                audioTrack.play()
                true
            }.getOrDefault(false)
            if (!started) {
                playing = false
                mainHandler.post { stop(); onFinished() }
                return@Thread
            }
            // Wait for the tone duration while remaining interruptible by stop().
            val deadline = System.currentTimeMillis() + HearingTest.TONE_DURATION_MS
            while (playing && System.currentTimeMillis() < deadline) {
                runCatching { Thread.sleep(20) }
            }
            playing = false
            mainHandler.post {
                stop()
                onFinished()
            }
        }.also { it.start() }
        return null
    }

    fun stop() {
        playing = false
        thread?.interrupt()
        thread = null
        runCatching { track?.stop() }
        runCatching { track?.release() }
        track = null
    }
}
