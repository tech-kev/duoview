package de.techkev.duoview.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitMathTest {

    @Test
    fun `Prozentwert wird auf 20 bis 80 begrenzt`() {
        assertEquals(20, SplitMath.clampPercent(5))
        assertEquals(80, SplitMath.clampPercent(95))
        assertEquals(42, SplitMath.clampPercent(42))
    }

    @Test
    fun `Verhaeltnis wird begrenzt und NaN faellt auf 50 Prozent`() {
        assertEquals(0.2f, SplitMath.clampRatio(0.01f), 0.0001f)
        assertEquals(0.8f, SplitMath.clampRatio(1.5f), 0.0001f)
        assertEquals(0.5f, SplitMath.clampRatio(Float.NaN), 0.0001f)
        assertEquals(0.33f, SplitMath.clampRatio(0.33f), 0.0001f)
    }

    @Test
    fun `Verhaeltnis aus Fingerposition`() {
        assertEquals(0.25f, SplitMath.ratioFromX(320f, 1280), 0.0001f)
        assertEquals(0.2f, SplitMath.ratioFromX(-50f, 1280), 0.0001f)
        assertEquals(0.8f, SplitMath.ratioFromX(1300f, 1280), 0.0001f)
        assertEquals(0.5f, SplitMath.ratioFromX(100f, 0), 0.0001f)
    }

    @Test
    fun `Verhaeltnis wird auf ganze Prozent gerundet`() {
        assertEquals(33, SplitMath.toPercent(0.334f))
        assertEquals(34, SplitMath.toPercent(0.335f))
        assertEquals(80, SplitMath.toPercent(0.99f))
    }

    @Test
    fun `Breite links beruecksichtigt die Balkenbreite`() {
        // 1280 px, 50 %, Linie 4 px: Mitte bei 640, links 638, Linie 638..642, rechts ab 642
        assertEquals(638, SplitMath.leftWidth(1280, 0.5f, 4))
        assertEquals(1280 - 638 - 4, SplitMath.rightWidth(1280, 0.5f, 4))
    }

    @Test
    fun `Breiten bleiben bei winzigen Flaechen nicht negativ`() {
        assertEquals(0, SplitMath.leftWidth(2, 0.2f, 10))
        assertEquals(0, SplitMath.rightWidth(2, 0.2f, 10))
    }
}
