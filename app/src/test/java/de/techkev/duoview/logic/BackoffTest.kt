package de.techkev.duoview.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class BackoffTest {

    @Test
    fun `Verzoegerung verdoppelt sich bis zum Maximum`() {
        val backoff = Backoff(initialMs = 5_000, maxMs = 60_000)
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L, 60_000L),
            (0..5).map { backoff.delayFor(it) })
    }

    @Test
    fun `sehr viele Versuche laufen nicht ueber`() {
        val backoff = Backoff(initialMs = 5_000, maxMs = 60_000)
        assertEquals(60_000L, backoff.delayFor(1_000))
        assertEquals(60_000L, backoff.delayFor(Int.MAX_VALUE))
    }

    @Test
    fun `negative Versuche zaehlen wie der erste`() {
        assertEquals(5_000L, Backoff().delayFor(-3))
    }

    @Test
    fun `Zaehler liefert steigende Verzoegerung und setzt zurueck`() {
        val counter = RetryCounter(Backoff(initialMs = 1_000, maxMs = 4_000))
        assertEquals(1_000L, counter.nextDelay())
        assertEquals(2_000L, counter.nextDelay())
        assertEquals(4_000L, counter.nextDelay())
        assertEquals(4_000L, counter.nextDelay())
        assertEquals(4, counter.failures)
        counter.reset()
        assertEquals(0, counter.failures)
        assertEquals(1_000L, counter.nextDelay())
    }
}
