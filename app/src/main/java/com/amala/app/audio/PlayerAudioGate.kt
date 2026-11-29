package com.amala.app.audio

/**
 * True while Amla Player is playing. Global-mode effects must stay off during
 * that time: on many phones session-0 effects also colour the Player's own
 * audio and their periodic reapply causes a ~1 s dropout.
 */
object PlayerAudioGate {
    @Volatile
    var active: Boolean = false
}
