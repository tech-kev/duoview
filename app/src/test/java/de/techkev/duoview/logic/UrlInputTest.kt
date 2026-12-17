package de.techkev.duoview.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlInputTest {

    @Test
    fun `leere Eingabe ist erlaubt`() {
        assertEquals(UrlCheck.Empty, UrlInput.check(""))
        assertEquals(UrlCheck.Empty, UrlInput.check("   "))
        assertEquals(UrlCheck.Empty, UrlInput.check(null))
    }

    @Test
    fun `gueltige URLs bleiben unveraendert`() {
        assertEquals(UrlCheck.Valid("http://192.168.0.50:8080/planer"), UrlInput.check("http://192.168.0.50:8080/planer"))
        assertEquals(UrlCheck.Valid("https://waage.local/"), UrlInput.check("  https://waage.local/ "))
    }

    @Test
    fun `fehlendes Schema wird mit http ergaenzt`() {
        assertEquals(UrlCheck.Valid("http://192.168.0.50:3000"), UrlInput.check("192.168.0.50:3000"))
        assertEquals(UrlCheck.Valid("http://planer.lan/x?y=1"), UrlInput.check("planer.lan/x?y=1"))
    }

    @Test
    fun `Schema wird kleingeschrieben`() {
        assertEquals(UrlCheck.Valid("https://Example.org"), UrlInput.check("HTTPS://Example.org"))
    }

    @Test
    fun `Hostnamen mit Unterstrich sind erlaubt`() {
        assertEquals(UrlCheck.Valid("http://my_server:8080/"), UrlInput.check("http://my_server:8080/"))
    }

    @Test
    fun `andere Schemata werden abgelehnt`() {
        assertTrue(UrlInput.check("ftp://server/datei") is UrlCheck.Invalid)
        assertTrue(UrlInput.check("javascript:alert(1)") is UrlCheck.Invalid)
        assertTrue(UrlInput.check("file:///sdcard/x.html") is UrlCheck.Invalid)
    }

    @Test
    fun `kaputte Eingaben werden abgelehnt`() {
        assertTrue(UrlInput.check("http://") is UrlCheck.Invalid)
        assertTrue(UrlInput.check("http://mein server/") is UrlCheck.Invalid)
        assertTrue(UrlInput.check("http://:8080/") is UrlCheck.Invalid)
    }

    @Test
    fun `Host wird kleingeschrieben extrahiert`() {
        assertEquals("waage.local", UrlInput.hostOf("https://user:pw@Waage.LOCAL:8443/x"))
        assertEquals("my_server", UrlInput.hostOf("http://my_server:8080/"))
        assertEquals("192.168.0.5", UrlInput.hostOf("http://192.168.0.5"))
        assertNull(UrlInput.hostOf(""))
        assertNull(UrlInput.hostOf(null))
        assertNull(UrlInput.hostOf("kein url"))
    }

    @Test
    fun `Hostvergleich ignoriert Gross-Kleinschreibung`() {
        assertTrue(UrlInput.sameHost("https://Planer.lan/a", "planer.lan"))
        assertTrue(!UrlInput.sameHost("https://planer.lan/a", "waage.lan"))
        assertTrue(!UrlInput.sameHost("", "planer.lan"))
    }
}
