package de.techkev.duoview.config

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigJsonTest {

    @Test
    fun `Export enthaelt Format, Version und alle exportierbaren Einstellungen`() {
        val json = JSONObject(ConfigJson.export(mapOf("left_url" to "http://planer")))
        assertEquals(ConfigJson.FORMAT, json.getString("format"))
        assertEquals(ConfigJson.VERSION, json.getInt("version"))
        val settings = json.getJSONObject("settings")
        assertEquals("http://planer", settings.getString("left_url"))
        // nicht gesetzte Werte erscheinen mit Default
        assertEquals(50, settings.getInt(Keys.SPLIT_PERCENT))
    }

    @Test
    fun `PIN und interne Werte werden nicht exportiert`() {
        val json = JSONObject(ConfigJson.export(mapOf(Keys.PIN_HASH to "salt:hash", Keys.FIRST_RUN_DONE to true)))
        val settings = json.getJSONObject("settings")
        assertFalse(settings.has(Keys.PIN_HASH))
        assertFalse(settings.has(Keys.FIRST_RUN_DONE))
    }

    @Test
    fun `Export und Import ergeben dieselben Werte`() {
        val values = mapOf(
            "left_url" to "http://planer:3000",
            "right_url" to "https://waage.lan",
            "right_label" to "Waage",
            Keys.SPLIT_PERCENT to 35,
            Keys.KEEP_SCREEN_ON to false,
            Keys.TOOLBAR_MODE to "always",
            "left_periodic_reload_min" to "30",
        )
        val result = ConfigJson.import(ConfigJson.export(values))
        assertTrue(result.warnings.toString(), result.warnings.isEmpty())
        for ((k, v) in values) assertEquals(k, v, result.values[k])
    }

    @Test
    fun `unbekannte und ungueltige Werte werden mit Warnung uebersprungen`() {
        val json = """
            {"format":"duoview-config","version":1,"settings":{
              "left_url":"http://ok",
              "gibtsnicht":1,
              "split_percent":"fuenfzig",
              "toolbar_mode":"manchmal",
              "divider_width_dp":99,
              "pin_hash":"x:y"
            }}
        """.trimIndent()
        val result = ConfigJson.import(json)
        assertEquals(mapOf<String, Any>("left_url" to "http://ok"), result.values)
        assertEquals(5, result.warnings.size)
    }

    @Test
    fun `URLs werden beim Import geprueft und normalisiert`() {
        val json = """{"format":"duoview-config","version":1,"settings":{"left_url":"planer.lan:3000","right_url":"ftp://x"}}"""
        val result = ConfigJson.import(json)
        assertEquals("http://planer.lan:3000", result.values["left_url"])
        assertFalse(result.values.containsKey("right_url"))
        assertEquals(1, result.warnings.size)
    }

    @Test(expected = ConfigImportException::class)
    fun `kein JSON wird abgelehnt`() {
        ConfigJson.import("das ist kein json")
    }

    @Test(expected = ConfigImportException::class)
    fun `fremdes Format wird abgelehnt`() {
        ConfigJson.import("""{"format":"anderes","settings":{}}""")
    }

    @Test(expected = ConfigImportException::class)
    fun `fehlende Einstellungen werden abgelehnt`() {
        ConfigJson.import("""{"format":"duoview-config","version":1}""")
    }
}
