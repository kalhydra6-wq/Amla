package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundPolicyTest {

    @Test
    fun timeoutIsClampedToAllowedChoices() {
        assertEquals(60_000L, BackgroundPolicy.timeoutMs(1))
        assertEquals(120_000L, BackgroundPolicy.timeoutMs(2))
        assertEquals(300_000L, BackgroundPolicy.timeoutMs(5))
        assertEquals(600_000L, BackgroundPolicy.timeoutMs(10))
        assertEquals(60_000L, BackgroundPolicy.timeoutMs(0))
        assertEquals(600_000L, BackgroundPolicy.timeoutMs(99))
    }

    @Test
    fun smartStopsOnlyAfterSilenceTimeout() {
        val now = 10_000_000L
        assertFalse(BackgroundPolicy.shouldStopOnSilence(BackgroundMode.SMART, true, now - 999_999, 2, now))
        assertFalse(BackgroundPolicy.shouldStopOnSilence(BackgroundMode.SMART, false, now - 119_999, 2, now))
        assertTrue(BackgroundPolicy.shouldStopOnSilence(BackgroundMode.SMART, false, now - 120_000, 2, now))
    }

    @Test
    fun smartNeverStopsWhileAppVisible() {
        val now = 10_000_000L
        assertFalse(
            BackgroundPolicy.shouldStopOnSilence(
                BackgroundMode.SMART, false, 0, 1, now, appVisible = true,
            ),
        )
    }

    @Test
    fun otherModesNeverStopOnSilence() {
        val now = 10_000_000L
        assertFalse(BackgroundPolicy.shouldStopOnSilence(BackgroundMode.ALWAYS, false, 0, 1, now))
        assertFalse(BackgroundPolicy.shouldStopOnSilence(BackgroundMode.MANUAL, false, 0, 1, now))
    }

    @Test
    fun appOpenModeDependsOnlyOnVisibility() {
        assertTrue(BackgroundPolicy.shouldRunWhileAppOpen(BackgroundMode.MANUAL, true))
        assertFalse(BackgroundPolicy.shouldRunWhileAppOpen(BackgroundMode.MANUAL, false))
        assertFalse(BackgroundPolicy.shouldRunWhileAppOpen(BackgroundMode.SMART, true))
        assertFalse(BackgroundPolicy.shouldRunWhileAppOpen(BackgroundMode.ALWAYS, false))
    }
}
