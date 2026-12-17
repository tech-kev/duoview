package de.techkev.duoview.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UserAgentsTest {

    private val fireUa = "Mozilla/5.0 (Linux; Android 9; KFONWI Build/PS7327; wv) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Version/4.0 Chrome/104.0.5112.97 Safari/537.36"

    @Test
    fun `Desktop-UA uebernimmt die Chrome-Version`() {
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/104.0.5112.97 Safari/537.36",
            UserAgents.toDesktop(fireUa),
        )
    }

    @Test
    fun `Desktop-UA enthaelt keine Mobil-Kennungen`() {
        val ua = UserAgents.toDesktop("Mozilla/5.0 (Linux; Android 9; wv) Chrome/90.0.1 Mobile Safari/537.36")
        assertFalse(ua.contains("Android"))
        assertFalse(ua.contains("Mobile"))
        assertFalse(ua.contains("wv"))
    }

    @Test
    fun `ohne erkennbare Chrome-Version gibt es einen festen Desktop-UA`() {
        assertEquals(UserAgents.toDesktop(null), UserAgents.toDesktop("irgendwas"))
        assertFalse(UserAgents.toDesktop(null).contains("Android"))
    }
}
