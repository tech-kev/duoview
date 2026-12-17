package de.techkev.duoview.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigSchemaTest {

    @Test
    fun `jede Seiten-Einstellung gibt es links und rechts`() {
        for (s in ConfigSchema.paneSettings) {
            assertNotNull(ConfigSchema.find("left_${s.key}"))
            assertNotNull(ConfigSchema.find("right_${s.key}"))
        }
        assertNull(ConfigSchema.find("url"))
    }

    @Test
    fun `Schluessel sind eindeutig`() {
        val keys = ConfigSchema.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `Defaults passen zu Typ, Bereich und erlaubten Werten`() {
        for (s in ConfigSchema.all) {
            assertTrue("${s.key}: ${s.default}", s.accepts(s.default))
        }
    }

    @Test
    fun `Bereichspruefung fuer Zahlen und Listen`() {
        val split = ConfigSchema.find(Keys.SPLIT_PERCENT)!!
        assertTrue(split.accepts(20))
        assertFalse(split.accepts(10))
        assertFalse(split.accepts("50"))
        val mode = ConfigSchema.find(Keys.TOOLBAR_MODE)!!
        assertTrue(mode.accepts("never"))
        assertFalse(mode.accepts("manchmal"))
    }

    @Test
    fun `Seiten tauschen vertauscht nur Seiten-Schluessel`() {
        val before = mapOf(
            "left_url" to "http://planer",
            "right_url" to "http://waage",
            "left_zoom" to 120,
            "right_auth_user" to "kevin",
            Keys.SPLIT_PERCENT to 30,
            "fremd" to true,
        )
        val after = ConfigSchema.swapSides(before)
        assertEquals("http://waage", after["left_url"])
        assertEquals("http://planer", after["right_url"])
        assertEquals(120, after["right_zoom"])
        assertEquals("kevin", after["left_auth_user"])
        // Seiten-Schluessel, die nur auf einer Seite gesetzt waren, fehlen danach auf der anderen
        assertFalse(after.containsKey("left_zoom"))
        assertFalse(after.containsKey("right_auth_user"))
        assertEquals(30, after[Keys.SPLIT_PERCENT])
        assertEquals(true, after["fremd"])
    }

    @Test
    fun `zweimal tauschen ergibt den Ausgangszustand`() {
        val m = mapOf("left_url" to "a", "right_url" to "b", "left_label" to "Planer")
        assertEquals(m, ConfigSchema.swapSides(ConfigSchema.swapSides(m)))
    }
}
