package de.techkev.duoview.config

import de.techkev.duoview.logic.UrlCheck
import de.techkev.duoview.logic.UrlInput
import org.json.JSONException
import org.json.JSONObject

class ConfigImportException(message: String) : Exception(message)

data class ImportResult(val values: Map<String, Any>, val warnings: List<String>)

/** Export/Import der Einstellungen als JSON. Arbeitet auf einfachen Maps, damit es ohne Android testbar ist. */
object ConfigJson {
    const val FORMAT = "duoview-config"
    const val VERSION = 1

    fun export(values: Map<String, Any?>): String {
        val settings = JSONObject()
        for (s in ConfigSchema.all.filter { it.exported }.sortedBy { it.key }) {
            val value = values[s.key]?.takeIf { s.accepts(it) } ?: s.default
            settings.put(s.key, value)
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("settings", settings)
            .toString(2)
    }

    fun import(json: String): ImportResult {
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            throw ConfigImportException("Die Datei ist kein gültiges JSON.")
        }
        if (root.optString("format") != FORMAT) throw ConfigImportException("Die Datei ist keine DuoView-Konfiguration.")
        val settings = root.optJSONObject("settings") ?: throw ConfigImportException("Die Datei enthält keine Einstellungen.")

        val values = linkedMapOf<String, Any>()
        val warnings = mutableListOf<String>()
        for (key in settings.keys()) {
            val setting = ConfigSchema.find(key)
            if (setting == null || !setting.exported) {
                warnings += "Unbekannte Einstellung übersprungen: $key"
                continue
            }
            var value: Any? = settings.opt(key)
            if (setting.type == SettingType.INT && value is Number && value.toDouble() == value.toInt().toDouble()) {
                value = value.toInt()
            }
            if (!setting.accepts(value)) {
                warnings += "Ungültiger Wert für $key übersprungen: $value"
                continue
            }
            if (ConfigSchema.isUrlKey(key)) {
                when (val check = UrlInput.check(value as String)) {
                    UrlCheck.Empty -> value = ""
                    is UrlCheck.Valid -> value = check.url
                    is UrlCheck.Invalid -> {
                        warnings += "Ungültige Adresse für $key übersprungen: ${check.reason}"
                        continue
                    }
                }
            }
            values[key] = value!!
        }
        return ImportResult(values, warnings)
    }
}
