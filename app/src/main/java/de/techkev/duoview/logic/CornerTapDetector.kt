package de.techkev.duoview.logic

/** Notausgang: erkennt [requiredTaps] Tipps in der Ecke innerhalb von [windowMs]. */
class CornerTapDetector(
    private val requiredTaps: Int = 5,
    private val windowMs: Long = 3_000,
) {
    private val taps = ArrayDeque<Long>()

    /** Liefert true, sobald die Folge vollständig ist. */
    fun onTap(timeMs: Long, inCorner: Boolean): Boolean {
        if (!inCorner) {
            taps.clear()
            return false
        }
        taps.addLast(timeMs)
        while (taps.isNotEmpty() && timeMs - taps.first() > windowMs) taps.removeFirst()
        if (taps.size >= requiredTaps) {
            taps.clear()
            return true
        }
        return false
    }

    companion object {
        fun isInTopRightCorner(x: Float, y: Float, width: Int, cornerPx: Int): Boolean =
            x >= width - cornerPx && y <= cornerPx
    }
}
