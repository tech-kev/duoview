package de.techkev.duoview.config

import de.techkev.duoview.logic.SplitMath

enum class SettingType { STRING, BOOLEAN, INT }

/**
 * Beschreibung einer Einstellung. Einzige Quelle für Schlüssel, Typ und Default.
 * [exported] = false: taucht weder im Export auf noch wird es importiert (PIN, interne Merker).
 */
data class Setting(
    val key: String,
    val type: SettingType,
    val default: Any,
    val exported: Boolean = true,
    val range: IntRange? = null,
    val allowed: Set<String>? = null,
) {
    fun accepts(value: Any?): Boolean = when (type) {
        SettingType.STRING -> value is String && (allowed == null || value in allowed)
        SettingType.BOOLEAN -> value is Boolean
        SettingType.INT -> value is Int && (range == null || value in range)
    }
}

enum class Side(val prefix: String) {
    LEFT("left_"),
    RIGHT("right_");

    fun key(name: String) = prefix + name
}

object Keys {
    const val SPLIT_PERCENT = "split_percent"
    const val DIVIDER_WIDTH_DP = "divider_width_dp"
    const val DIVIDER_COLOR = "divider_color"
    const val LIVE_DRAG = "live_drag"
    const val ORIENTATION = "orientation"
    const val CLOCK_BAR = "clock_bar"
    const val TOOLBAR_MODE = "toolbar_mode"
    const val TOOLBAR_HIDE_SECONDS = "toolbar_hide_seconds"
    const val KEEP_SCREEN_ON = "keep_screen_on"
    const val AUTO_RELOAD_ON_ERROR = "auto_reload_on_error"
    const val RELOAD_ON_NETWORK = "reload_on_network"
    const val RELOAD_ON_SCREEN_ON = "reload_on_screen_on"
    const val START_ON_BOOT = "start_on_boot"
    const val PULL_TO_REFRESH = "pull_to_refresh"
    const val REDIRECT_HOME = "redirect_home"
    const val FIRE_LAUNCHER_ALLOWED = "fire_launcher_allowed"
    const val PIN_HASH = "pin_hash"
    const val FIRST_RUN_DONE = "first_run_done"
    const val PENDING_RELOAD_ALL = "pending_reload_all"

    // Seiten-Einstellungen, jeweils mit Präfix "left_"/"right_"
    const val URL = "url"
    const val LABEL = "label"
    const val ZOOM = "zoom"
    const val TEXT_ZOOM = "text_zoom"
    const val DESKTOP_UA = "desktop_ua"
    const val PERIODIC_RELOAD_MIN = "periodic_reload_min"
    const val ACCEPT_INSECURE_CERTS = "accept_insecure_certs"
    const val AUTH_USER = "auth_user"
    const val AUTH_PASSWORD = "auth_password"
    const val HANDLE_X = "handle_x"
    const val HANDLE_Y = "handle_y"
}

object ConfigSchema {
    const val ZOOM_MIN = 30
    const val ZOOM_MAX = 300

    val ORIENTATIONS = setOf("landscape", "sensor_landscape", "sensor")
    val TOOLBAR_MODES = setOf("auto", "always", "never")
    val DIVIDER_COLORS = setOf("#FF424242", "#FF000000", "#FF9E9E9E", "#FFFFFFFF", "#FF1E88E5", "#FFFB8C00")

    val global: List<Setting> = listOf(
        Setting(Keys.SPLIT_PERCENT, SettingType.INT, SplitMath.DEFAULT_PERCENT,
            range = SplitMath.MIN_PERCENT..SplitMath.MAX_PERCENT),
        Setting(Keys.DIVIDER_WIDTH_DP, SettingType.INT, 4, range = 1..16),
        Setting(Keys.DIVIDER_COLOR, SettingType.STRING, "#FF424242", allowed = DIVIDER_COLORS),
        Setting(Keys.LIVE_DRAG, SettingType.BOOLEAN, false),
        Setting(Keys.ORIENTATION, SettingType.STRING, "landscape", allowed = ORIENTATIONS),
        Setting(Keys.CLOCK_BAR, SettingType.BOOLEAN, true),
        Setting(Keys.TOOLBAR_MODE, SettingType.STRING, "auto", allowed = TOOLBAR_MODES),
        Setting(Keys.TOOLBAR_HIDE_SECONDS, SettingType.STRING, "5", allowed = setOf("3", "5", "10", "20", "60")),
        Setting(Keys.KEEP_SCREEN_ON, SettingType.BOOLEAN, true),
        Setting(Keys.AUTO_RELOAD_ON_ERROR, SettingType.BOOLEAN, true),
        Setting(Keys.RELOAD_ON_NETWORK, SettingType.BOOLEAN, true),
        Setting(Keys.RELOAD_ON_SCREEN_ON, SettingType.BOOLEAN, true),
        Setting(Keys.START_ON_BOOT, SettingType.BOOLEAN, true),
        Setting(Keys.PULL_TO_REFRESH, SettingType.BOOLEAN, true),
        Setting(Keys.REDIRECT_HOME, SettingType.BOOLEAN, true),
        Setting(Keys.FIRE_LAUNCHER_ALLOWED, SettingType.BOOLEAN, false, exported = false),
        Setting(Keys.PIN_HASH, SettingType.STRING, "", exported = false),
        Setting(Keys.FIRST_RUN_DONE, SettingType.BOOLEAN, false, exported = false),
        Setting(Keys.PENDING_RELOAD_ALL, SettingType.BOOLEAN, false, exported = false),
    )

    /** Schlüssel ohne Präfix. */
    val paneSettings: List<Setting> = listOf(
        Setting(Keys.URL, SettingType.STRING, ""),
        Setting(Keys.LABEL, SettingType.STRING, ""),
        Setting(Keys.ZOOM, SettingType.INT, 100, range = ZOOM_MIN..ZOOM_MAX),
        Setting(Keys.TEXT_ZOOM, SettingType.INT, 100, range = 50..300),
        Setting(Keys.DESKTOP_UA, SettingType.BOOLEAN, false),
        Setting(Keys.PERIODIC_RELOAD_MIN, SettingType.STRING, "0",
            allowed = setOf("0", "5", "15", "30", "60", "120", "360", "720", "1440")),
        Setting(Keys.ACCEPT_INSECURE_CERTS, SettingType.BOOLEAN, false),
        Setting(Keys.AUTH_USER, SettingType.STRING, ""),
        Setting(Keys.AUTH_PASSWORD, SettingType.STRING, ""),
        // Griff-Position in % der freien Fläche, gemessen von der äußeren unteren Ecke.
        Setting(Keys.HANDLE_X, SettingType.INT, 0, range = 0..100),
        Setting(Keys.HANDLE_Y, SettingType.INT, 0, range = 0..100),
    )

    val all: List<Setting> = global + Side.entries.flatMap { side ->
        paneSettings.map { it.copy(key = side.key(it.key)) }
    }

    private val byKey = all.associateBy { it.key }

    fun find(key: String): Setting? = byKey[key]

    fun isUrlKey(key: String) = Side.entries.any { it.key(Keys.URL) == key }

    /** Vertauscht alle Seiten-Einstellungen links/rechts, alles andere bleibt. */
    fun swapSides(values: Map<String, Any?>): Map<String, Any?> = values.mapKeys { (key, _) ->
        when {
            key.startsWith(Side.LEFT.prefix) && find(key) != null -> Side.RIGHT.prefix + key.removePrefix(Side.LEFT.prefix)
            key.startsWith(Side.RIGHT.prefix) && find(key) != null -> Side.LEFT.prefix + key.removePrefix(Side.RIGHT.prefix)
            else -> key
        }
    }
}
