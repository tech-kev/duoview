package de.techkev.duoview.logic

object UserAgents {
    private const val FALLBACK_CHROME = "104.0.5112.97"
    private val chromeVersion = Regex("Chrome/([0-9.]+)")

    /** Desktop-Linux-UA mit derselben Chrome-Version wie die WebView, damit Feature-Erkennung stimmt. */
    fun toDesktop(defaultUa: String?): String {
        val version = defaultUa?.let { chromeVersion.find(it)?.groupValues?.get(1) } ?: FALLBACK_CHROME
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }
}
