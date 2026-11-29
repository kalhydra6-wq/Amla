package com.amala.app.audio

import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.Equalizer
import com.amala.app.model.LoudnessMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sin

/**
 * Plays a quiet test tone through Amla's OWN AudioTrack with the EQ attached.
 * This proves whether the equalizer engine works, independent of the system output.
 */
object DspSelfTest {

    private var track: AudioTrack? = null
    private var eq: Equalizer? = null
    private var thread: Thread? = null
    @Volatile
    private var running = false
    private val _estimatedLufs = MutableStateFlow<Float?>(null)
    val estimatedLufs: StateFlow<Float?> = _estimatedLufs.asStateFlow()

    val isRunning: Boolean get() = running

    fun start(minLevel: Int, maxLevel: Int) {
        stop()
        _estimatedLufs.value = null
        val sampleRate = 44_100
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRate / 5)
        val audioTrack = runCatching {
            AudioTrack(
                android.media.AudioManager.STREAM_MUSIC,
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
                AudioTrack.MODE_STREAM,
            )
        }.getOrNull() ?: return

        val eqEffect = runCatching {
            Equalizer(1, audioTrack.audioSessionId).apply {
                // Strong, obvious curve so the difference cannot be missed.
                val range = bandLevelRange
                val low = range[0].toInt()
                val high = range[1].toInt()
                for (band in 0 until numberOfBands) {
                    val boost = if (band == 0) high else low
                    setBandLevel(band.toShort(), boost.toShort().coerceIn(low.toShort(), high.toShort()))
                }
                setEnabled(true)
            }
        }.getOrNull()
        eq = eqEffect
        track = audioTrack

        running = true
        thread = Thread {
            val samples = ShortArray(bufferSize / 2)
            var phase = 0.0
            audioTrack.play()
            while (running) {
                for (i in samples.indices) {
                    // 220 Hz + 4 kHz mixed, so one band is boosted and one is cut.
                    val t = phase + i
                    val value = (sin(2.0 * Math.PI * 220.0 * t / sampleRate) * 0.4 +
                        sin(2.0 * Math.PI * 4000.0 * t / sampleRate) * 0.4)
                    samples[i] = (value * 6_000).toInt().toShort()
                }
                phase += samples.size
                if (((phase / samples.size).toLong() % 16L) == 0L) {
                    _estimatedLufs.value = LoudnessMath.estimatedLufs(LoudnessMath.rms(samples))
                }
                runCatching { audioTrack.write(samples, 0, samples.size) }
            }
        }.also { it.start() }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
        runCatching { eq?.release() }
        runCatching { track?.stop() }
        runCatching { track?.release() }
        eq = null
        track = null
        _estimatedLufs.value = null
    }
}
