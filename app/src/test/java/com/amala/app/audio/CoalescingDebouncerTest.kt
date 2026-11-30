package com.amala.app.audio

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoalescingDebouncerTest {

    @Test
    fun coalescesRapidUpdatesIntoLastValue() = runTest {
        val debouncer = CoalescingDebouncer(40L)
        val applied = mutableListOf<Int>()

        debouncer.schedule(this) { applied.add(1) }
        debouncer.schedule(this) { applied.add(2) }
        debouncer.schedule(this) { applied.add(3) }
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(3), applied)
    }

    @Test
    fun doesNotRunBeforeDelay() = runTest {
        val debouncer = CoalescingDebouncer(40L)
        var ran = false
        debouncer.schedule(this) { ran = true }
        testScheduler.advanceTimeBy(20L)
        assertEquals(false, ran)
        testScheduler.advanceTimeBy(25L)
        assertEquals(true, ran)
    }

    @Test
    fun cancelledScheduleNeverRuns() = runTest {
        val debouncer = CoalescingDebouncer(40L)
        var count = 0
        debouncer.schedule(this) { count++ }
        debouncer.cancel()
        testScheduler.advanceUntilIdle()
        assertEquals(0, count)
    }
}
