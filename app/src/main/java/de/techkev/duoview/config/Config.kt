package de.techkev.duoview.config

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import de.techkev.duoview.logic.SplitMath

enum class ToolbarMode(val value: String) {
    AUTO("auto"),
    ALWAYS("always"),
    NEVER("never");

    companion object {
        fun from(value: String) = entries.firstOrNull { it.value == value } ?: AUTO
    }
}

data class PaneConfig(
    val url: String = "",
    val label: String = "",
    val zoom: Int = 100,
    val textZoom: Int = 100,
    val desktopUa: Boolean = false,
    val periodicReloadMin: Int = 0,
    val acceptInsecureCerts: Boolean = false,
    val authUser: String = "",
    val authPassword: String = "",
    val handleX: Int = 0,
    val handleY: Int = 0,
)

data class PaneUiConfig(
    val toolbarMode: ToolbarMode = ToolbarMode.AUTO,
    val toolbarHideMs: Long = 5_000,
    val autoReloadOnError: Boolean = true,
    val pullToRefresh: Boolean = true,
)

/**
 * Zugriff auf die Einstellungen. Die Einstellungsseite schreibt direkt in dieselben
 * Default-SharedPreferences, Defaults und Typen kommen aus [ConfigSchema].
 */
class Config(private val prefs: SharedPreferences) {

    /** Schreibt fehlende Defaults, damit die Einstellungsseite ohne XML-Defaults korrekte Werte zeigt. */
    fun ensureDefaults() {
        val all = prefs.all
        prefs.edit {
            for (s in ConfigSchema.all) {
                if (!s.accepts(all[s.key])) put(s.key, s.default)
            }
        }
    }

    fun string(key: String): String = read(key) { prefs.getString(key, it as String) ?: it }
    fun bool(key: String): Boolean = read(key) { prefs.getBoolean(key, it as Boolean) }
    fun int(key: String): Int = read(key) { prefs.getInt(key, it as Int) }

    private inline fun <T> read(key: String, getter: (Any) -> T): T {
        val default = requireNotNull(ConfigSchema.find(key)) { "Unbekannte Einstellung $key" }.default
        return try {
            getter(default)
        } catch (_: ClassCastException) {
            @Suppress("UNCHECKED_CAST")
            default as T
        }
    }

    val splitPercent get() = SplitMath.clampPercent(int(Keys.SPLIT_PERCENT))
    fun setSplitPercent(percent: Int) = prefs.edit { putInt(Keys.SPLIT_PERCENT, SplitMath.clampPercent(percent)) }

    val dividerWidthDp get() = int(Keys.DIVIDER_WIDTH_DP)
    val dividerColor: Int
        get() = try {
            android.graphics.Color.parseColor(string(Keys.DIVIDER_COLOR))
        } catch (_: IllegalArgumentException) {
            0xFF424242.toInt()
        }
    val liveDrag get() = bool(Keys.LIVE_DRAG)
    val orientation get() = string(Keys.ORIENTATION)
    val clockBar get() = bool(Keys.CLOCK_BAR)
    val keepScreenOn get() = bool(Keys.KEEP_SCREEN_ON)
    val reloadOnNetwork get() = bool(Keys.RELOAD_ON_NETWORK)
    val reloadOnScreenOn get() = bool(Keys.RELOAD_ON_SCREEN_ON)
    val startOnBoot get() = bool(Keys.START_ON_BOOT)
    val redirectHome get() = bool(Keys.REDIRECT_HOME)

    /** Gesetzt durch „Fire-Launcher öffnen“: Home-Umleitung ruht, bis DuoView wieder erscheint. */
    val fireLauncherAllowed get() = bool(Keys.FIRE_LAUNCHER_ALLOWED)
    fun setFireLauncherAllowed(value: Boolean) = prefs.edit { putBoolean(Keys.FIRE_LAUNCHER_ALLOWED, value) }

    val pinHash get() = string(Keys.PIN_HASH)
    val hasPin get() = pinHash.isNotEmpty()
    fun setPinHash(hash: String) = prefs.edit { putString(Keys.PIN_HASH, hash) }

    val isFirstRun get() = !bool(Keys.FIRST_RUN_DONE)
    fun markFirstRunDone() = prefs.edit { putBoolean(Keys.FIRST_RUN_DONE, true) }

    fun requestReloadAll() = prefs.edit { putBoolean(Keys.PENDING_RELOAD_ALL, true) }
    fun consumeReloadAll(): Boolean {
        val pending = bool(Keys.PENDING_RELOAD_ALL)
        if (pending) prefs.edit { putBoolean(Keys.PENDING_RELOAD_ALL, false) }
        return pending
    }

    fun pane(side: Side) = PaneConfig(
        url = string(side.key(Keys.URL)).trim(),
        label = string(side.key(Keys.LABEL)).trim(),
        zoom = int(side.key(Keys.ZOOM)).coerceIn(ConfigSchema.ZOOM_MIN, ConfigSchema.ZOOM_MAX),
        textZoom = int(side.key(Keys.TEXT_ZOOM)),
        desktopUa = bool(side.key(Keys.DESKTOP_UA)),
        periodicReloadMin = string(side.key(Keys.PERIODIC_RELOAD_MIN)).toIntOrNull() ?: 0,
        acceptInsecureCerts = bool(side.key(Keys.ACCEPT_INSECURE_CERTS)),
        authUser = string(side.key(Keys.AUTH_USER)),
        authPassword = string(side.key(Keys.AUTH_PASSWORD)),
        handleX = int(side.key(Keys.HANDLE_X)).coerceIn(0, 100),
        handleY = int(side.key(Keys.HANDLE_Y)).coerceIn(0, 100),
    )

    fun setZoom(side: Side, zoom: Int) =
        prefs.edit { putInt(side.key(Keys.ZOOM), zoom.coerceIn(ConfigSchema.ZOOM_MIN, ConfigSchema.ZOOM_MAX)) }

    fun setHandlePosition(side: Side, x: Int, y: Int) = prefs.edit {
        putInt(side.key(Keys.HANDLE_X), x.coerceIn(0, 100))
        putInt(side.key(Keys.HANDLE_Y), y.coerceIn(0, 100))
    }

    fun paneUi() = PaneUiConfig(
        toolbarMode = ToolbarMode.from(string(Keys.TOOLBAR_MODE)),
        toolbarHideMs = (string(Keys.TOOLBAR_HIDE_SECONDS).toLongOrNull() ?: 5L) * 1_000,
        autoReloadOnError = bool(Keys.AUTO_RELOAD_ON_ERROR),
        pullToRefresh = bool(Keys.PULL_TO_REFRESH),
    )

    fun swapPanes() {
        val paneKeys = ConfigSchema.all.map { it.key }.filter { it.startsWith(Side.LEFT.prefix) || it.startsWith(Side.RIGHT.prefix) }
        val current = paneKeys.associateWith { prefs.all[it] }.filterValues { it != null }
        val swapped = ConfigSchema.swapSides(current)
        prefs.edit {
            paneKeys.forEach { remove(it) }
            swapped.forEach { (k, v) -> put(k, v!!) }
        }
        ensureDefaults()
    }

    fun exportJson(): String = ConfigJson.export(prefs.all)

    fun importValues(values: Map<String, Any>) {
        prefs.edit { values.forEach { (k, v) -> put(k, v) } }
        ensureDefaults()
    }

    private fun SharedPreferences.Editor.put(key: String, value: Any) {
        when (value) {
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
        }
    }

    companion object {
        fun of(context: Context) = Config(PreferenceManager.getDefaultSharedPreferences(context.applicationContext))
    }
}
