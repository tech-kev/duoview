package de.techkev.duoview.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerTapDetectorTest {

    @Test
    fun `fuenf schnelle Tipps in der Ecke loesen aus`() {
        val d = CornerTapDetector(requiredTaps = 5, windowMs = 3_000)
        repeat(4) { assertFalse(d.onTap(1_000L + it * 300, inCorner = true)) }
        assertTrue(d.onTap(2_500, inCorner = true))
    }

    @Test
    fun `nach dem Ausloesen beginnt die Zaehlung neu`() {
        val d = CornerTapDetector(requiredTaps = 3, windowMs = 3_000)
        d.onTap(0, true); d.onTap(100, true)
        assertTrue(d.onTap(200, true))
        assertFalse(d.onTap(300, true))
    }

    @Test
    fun `zu langsame Tipps loesen nicht aus`() {
        val d = CornerTapDetector(requiredTaps = 5, windowMs = 3_000)
        var t = 0L
        repeat(10) {
            assertFalse(d.onTap(t, inCorner = true))
            t += 1_000
        }
    }

    @Test
    fun `ein Tipp ausserhalb der Ecke setzt zurueck`() {
        val d = CornerTapDetector(requiredTaps = 5, windowMs = 3_000)
        repeat(4) { d.onTap(it * 100L, true) }
        assertFalse(d.onTap(450, inCorner = false))
        assertFalse(d.onTap(500, inCorner = true))
    }

    @Test
    fun `Ecke oben rechts wird erkannt`() {
        assertTrue(CornerTapDetector.isInTopRightCorner(1270f, 5f, width = 1280, cornerPx = 96))
        assertFalse(CornerTapDetector.isInTopRightCorner(1100f, 5f, width = 1280, cornerPx = 96))
        assertFalse(CornerTapDetector.isInTopRightCorner(1270f, 200f, width = 1280, cornerPx = 96))
    }
}
