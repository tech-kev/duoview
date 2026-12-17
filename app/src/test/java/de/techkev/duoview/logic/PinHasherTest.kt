package de.techkev.duoview.logic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `richtige PIN wird erkannt, falsche nicht`() {
        val stored = PinHasher.hash("1234")
        assertTrue(PinHasher.verify("1234", stored))
        assertFalse(PinHasher.verify("1235", stored))
        assertFalse(PinHasher.verify("", stored))
    }

    @Test
    fun `gleiche PIN ergibt dank Salt unterschiedliche Hashes`() {
        assertNotEquals(PinHasher.hash("1234"), PinHasher.hash("1234"))
    }

    @Test
    fun `PIN steht nicht im Klartext im Hash`() {
        assertFalse(PinHasher.hash("987654").contains("987654"))
    }

    @Test
    fun `kaputter oder leerer Hash akzeptiert nichts`() {
        assertFalse(PinHasher.verify("1234", null))
        assertFalse(PinHasher.verify("1234", ""))
        assertFalse(PinHasher.verify("1234", "ohne-trenner"))
    }

    @Test
    fun `nur 4 bis 12 Ziffern sind gueltig`() {
        assertTrue(PinHasher.isValidPin("1234"))
        assertTrue(PinHasher.isValidPin("123456789012"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("1234567890123"))
        assertFalse(PinHasher.isValidPin("12a4"))
    }
}
