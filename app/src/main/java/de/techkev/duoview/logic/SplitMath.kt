package de.techkev.duoview.logic

import kotlin.math.roundToInt

/** Rechnet Trennbalken-Position und Pane-Breiten. Verhältnis = Position der Balkenmitte / Gesamtbreite. */
object SplitMath {
    const val MIN_PERCENT = 20
    const val MAX_PERCENT = 80
    const val DEFAULT_PERCENT = 50

    private const val MIN_RATIO = MIN_PERCENT / 100f
    private const val MAX_RATIO = MAX_PERCENT / 100f

    fun clampPercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun clampRatio(ratio: Float): Float =
        if (ratio.isNaN()) DEFAULT_PERCENT / 100f else ratio.coerceIn(MIN_RATIO, MAX_RATIO)

    fun ratioFromX(x: Float, width: Int): Float =
        if (width <= 0) DEFAULT_PERCENT / 100f else clampRatio(x / width)

    fun toPercent(ratio: Float): Int = clampPercent((clampRatio(ratio) * 100f).roundToInt())

    fun leftWidth(total: Int, ratio: Float, lineWidth: Int): Int {
        val usable = (total - lineWidth).coerceAtLeast(0)
        val left = (total * clampRatio(ratio) - lineWidth / 2f).roundToInt()
        return left.coerceIn(0, usable)
    }

    fun rightWidth(total: Int, ratio: Float, lineWidth: Int): Int =
        (total - lineWidth - leftWidth(total, ratio, lineWidth)).coerceAtLeast(0)
}
