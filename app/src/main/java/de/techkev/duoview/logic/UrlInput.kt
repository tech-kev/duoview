package de.techkev.duoview.logic

import java.net.URI

sealed interface UrlCheck {
    data object Empty : UrlCheck
    data class Valid(val url: String) : UrlCheck
    data class Invalid(val reason: String) : UrlCheck
}

/** Prüft und normalisiert die URL-Eingaben aus den Einstellungen. Nur http/https. */
object UrlInput {

    private val schemeRegex = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")
    private val hostRegex = Regex("^[A-Za-z0-9._~-]+$")

    fun check(raw: String?): UrlCheck {
        val input = raw?.trim().orEmpty()
        if (input.isEmpty()) return UrlCheck.Empty
        if (input.any { it.isWhitespace() }) return UrlCheck.Invalid("Die Adresse darf keine Leerzeichen enthalten.")

        val schemeMatch = schemeRegex.find(input)
        val hasScheme = schemeMatch != null && input.startsWith(schemeMatch.value + "//")
        val url = when {
            hasScheme -> schemeMatch!!.groupValues[1].lowercase() + input.substring(schemeMatch.groupValues[1].length)
            // "host:port" sieht aus wie ein Schema; ohne "//" ist es keins, wenn nach dem ":" eine Zahl folgt.
            schemeMatch != null && !looksLikeHostPort(input) ->
                return UrlCheck.Invalid("Nur http:// und https:// werden unterstützt.")
            else -> "http://$input"
        }
        val scheme = url.substringBefore("://")
        if (scheme != "http" && scheme != "https") return UrlCheck.Invalid("Nur http:// und https:// werden unterstützt.")
        if (hostOf(url) == null) return UrlCheck.Invalid("Die Adresse enthält keinen gültigen Servernamen.")
        return UrlCheck.Valid(url)
    }

    /** Host in Kleinbuchstaben oder null. Kommt auch mit Unterstrichen im Hostnamen klar, die java.net.URI ablehnt. */
    fun hostOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return null
        }
        uri.host?.takeIf { it.isNotBlank() }?.let { return it.lowercase().removeSurrounding("[", "]") }
        val authority = uri.rawAuthority ?: return null
        val host = authority.substringAfterLast('@').substringBefore(':')
        return host.takeIf { it.isNotEmpty() && hostRegex.matches(it) }?.lowercase()
    }

    fun sameHost(url: String?, host: String?): Boolean {
        val a = hostOf(url) ?: return false
        return host != null && a == host.lowercase()
    }

    private fun looksLikeHostPort(input: String): Boolean {
        val afterColon = input.substringAfter(':')
        return afterColon.takeWhile { it != '/' && it != '?' && it != '#' }.let { it.isNotEmpty() && it.all(Char::isDigit) }
    }
}
