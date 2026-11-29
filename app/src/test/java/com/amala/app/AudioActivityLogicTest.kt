package com.amala.app

import com.amala.app.audio.AudioActivityLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioActivityLogicTest {

    @Test
    fun `level above threshold activates after one second`() {
        var state = AudioActivityLogic.State()
        state = AudioActivityLogic.step(state, -30f, false, 500L)
        assertFalse(state.active)
        state = AudioActivityLogic.step(state, -30f, false, 600L)
        assertTrue(state.active)
        assertTrue(state.source.contains("level"))
    }

    @Test
    fun `silence deactivates after two seconds`() {
        var state = AudioActivityLogic.State(active = true)
        state = AudioActivityLogic.step(state, -60f, false, 1_000L)
        assertTrue(state.active)
        state = AudioActivityLogic.step(state, -60f, false, 1_100L)
        assertFalse(state.active)
    }

    @Test
    fun `playback callback keeps audio active without level`() {
        var state = AudioActivityLogic.State()
        state = AudioActivityLogic.step(state, null, true, 1_000L)
        assertTrue(state.active)
        assertTrue(state.source.contains("playback"))
    }

    @Test
    fun `flicker does not immediately flip state`() {
        var state = AudioActivityLogic.State(active = true)
        state = AudioActivityLogic.step(state, -60f, false, 500L)
        assertTrue(state.active)
        state = AudioActivityLogic.step(state, -30f, false, 500L)
        assertTrue(state.active)
    }
}
