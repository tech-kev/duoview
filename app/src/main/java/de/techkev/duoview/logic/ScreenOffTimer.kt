package de.techkev.duoview.logic

/**
 * Merkt sich, wann das Display ausging, und entscheidet beim Einschalten, ob neu geladen wird.
 * Kurzes Aus/An (versehentlicher Druck auf die Ein-/Aus-Taste) löst nichts aus.
 */
class ScreenOffTimer(private val minOffMs: Long = 60_000) {
    private var offSince: Long? = null

    fun onScreenOff(timeMs: Long) {
        // Mehrfaches SCREEN_OFF ohne SCREEN_ON dazwischen: der erste Zeitpunkt zählt.
        if (offSince == null) offSince = timeMs
    }

    /** Liefert true, wenn das Display mindestens [minOffMs] aus war. */
    fun onScreenOn(timeMs: Long): Boolean {
        val since = offSince ?: return false
        offSince = null
        return timeMs - since >= minOffMs
    }
}
