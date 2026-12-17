package de.techkev.duoview.logic

import kotlin.math.abs

/**
 * Erkennt „nach unten ziehen zum Neuladen“, ohne der WebView Touch-Events wegzunehmen.
 * Alle Werte in Pixeln. [pull] ist die gedämpfte Strecke, die der Indikator nach unten wandert.
 *
 * Abgebrochen wird bei Bewegung nach oben, überwiegend seitlicher Bewegung, zweitem Finger
 * oder wenn [block] gerufen wird (z. B. weil die Seite selbst scrollt).
 */
class PullGesture(
    private val slopPx: Float,
    private val triggerPx: Float,
    private val maxPx: Float,
) {
    private var startX = 0f
    private var startY = 0f
    private var tracking = false

    var pulling = false
        private set
    var pull = 0f
        private set

    /** 0..1, ab 1 löst Loslassen das Neuladen aus. */
    val progress: Float get() = (pull / triggerPx).coerceIn(0f, 1f)

    fun down(x: Float, y: Float, canStart: Boolean) {
        startX = x
        startY = y
        tracking = canStart
        pulling = false
        pull = 0f
    }

    /** Liefert true, solange der Indikator sichtbar sein soll. */
    fun move(x: Float, y: Float): Boolean {
        if (!tracking) return false
        val dx = x - startX
        val dy = y - startY
        if (!pulling) {
            when {
                dy < -slopPx || (abs(dx) > slopPx && abs(dx) * 1.5f > dy) -> tracking = false
                dy > slopPx -> {
                    pulling = true
                    // Ab hier zählen, damit der Indikator nicht springt.
                    startY += slopPx
                }
            }
            if (!pulling) return false
        }
        pull = ((y - startY) * DAMPING).coerceIn(0f, maxPx)
        return true
    }

    /** Fingerwechsel, Mehrfinger-Geste oder die Seite scrollt selbst: Geste verwerfen. */
    fun block() {
        tracking = false
        pulling = false
        pull = 0f
    }

    /** Liefert true, wenn neu geladen werden soll. */
    fun up(): Boolean {
        val triggered = pulling && pull >= triggerPx
        block()
        return triggered
    }

    private companion object {
        const val DAMPING = 0.5f
    }
}
