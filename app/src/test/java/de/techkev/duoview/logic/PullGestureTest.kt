package de.techkev.duoview.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullGestureTest {

    private fun gesture() = PullGesture(slopPx = 10f, triggerPx = 50f, maxPx = 80f)

    @Test
    fun `weit genug nach unten gezogen loest aus`() {
        val g = gesture()
        g.down(100f, 100f, canStart = true)
        assertTrue(g.move(100f, 140f))
        assertTrue(g.move(102f, 220f))
        assertEquals(1f, g.progress)
        assertTrue(g.up())
    }

    @Test
    fun `zu kurz gezogen loest nicht aus`() {
        val g = gesture()
        g.down(100f, 100f, canStart = true)
        g.move(100f, 150f)
        assertTrue(g.pulling)
        assertFalse(g.up())
    }

    @Test
    fun `Strecke ist gedaempft und begrenzt`() {
        val g = gesture()
        g.down(0f, 0f, canStart = true)
        g.move(0f, 20f)
        // 20 - Slop 10 = 10, gedämpft 5
        assertEquals(5f, g.pull)
        g.move(0f, 1_000f)
        assertEquals(80f, g.pull)
    }

    @Test
    fun `ohne Startfreigabe passiert nichts`() {
        val g = gesture()
        g.down(0f, 0f, canStart = false)
        assertFalse(g.move(0f, 300f))
        assertFalse(g.up())
    }

    @Test
    fun `seitliche Bewegung bricht ab`() {
        val g = gesture()
        g.down(0f, 0f, canStart = true)
        assertFalse(g.move(40f, 15f))
        assertFalse(g.move(40f, 300f))
        assertFalse(g.up())
    }

    @Test
    fun `erst nach oben, dann nach unten bricht ab`() {
        val g = gesture()
        g.down(0f, 100f, canStart = true)
        assertFalse(g.move(0f, 80f))
        assertFalse(g.move(0f, 400f))
        assertFalse(g.up())
    }

    @Test
    fun `block mitten in der Geste verwirft sie`() {
        val g = gesture()
        g.down(0f, 0f, canStart = true)
        g.move(0f, 200f)
        g.block()
        assertFalse(g.move(0f, 300f))
        assertFalse(g.up())
    }
}
