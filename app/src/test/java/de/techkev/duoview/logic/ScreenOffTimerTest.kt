package de.techkev.duoview.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOffTimerTest {

    @Test
    fun `lange aus loest beim Einschalten aus`() {
        val t = ScreenOffTimer(minOffMs = 60_000)
        t.onScreenOff(1_000)
        assertTrue(t.onScreenOn(61_000))
    }

    @Test
    fun `kurzes Aus und An loest nicht aus`() {
        val t = ScreenOffTimer(minOffMs = 60_000)
        t.onScreenOff(1_000)
        assertFalse(t.onScreenOn(30_000))
    }

    @Test
    fun `Einschalten ohne vorheriges Ausschalten loest nicht aus`() {
        assertFalse(ScreenOffTimer().onScreenOn(100_000))
    }

    @Test
    fun `jedes Ausschalten loest hoechstens einmal aus`() {
        val t = ScreenOffTimer(minOffMs = 60_000)
        t.onScreenOff(0)
        assertTrue(t.onScreenOn(120_000))
        assertFalse(t.onScreenOn(240_000))
    }

    @Test
    fun `wiederholtes Ausschalten zaehlt ab dem ersten Mal`() {
        val t = ScreenOffTimer(minOffMs = 60_000)
        t.onScreenOff(0)
        t.onScreenOff(50_000)
        assertTrue(t.onScreenOn(70_000))
    }
}
