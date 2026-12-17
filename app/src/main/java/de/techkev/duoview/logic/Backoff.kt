package de.techkev.duoview.logic

/** Exponentieller Backoff: initialMs, initialMs*2, … gedeckelt auf maxMs. attempt ist 0-basiert. */
class Backoff(
    private val initialMs: Long = 5_000,
    private val maxMs: Long = 60_000,
) {
    fun delayFor(attempt: Int): Long {
        var delay = initialMs
        repeat(attempt.coerceIn(0, 32)) {
            delay *= 2
            if (delay >= maxMs) return maxMs
        }
        return delay.coerceAtMost(maxMs)
    }
}

/** Zählt aufeinanderfolgende Fehlschläge und liefert die passende Wartezeit. */
class RetryCounter(private val backoff: Backoff) {
    var failures: Int = 0
        private set

    fun nextDelay(): Long = backoff.delayFor(failures).also { failures++ }

    fun reset() {
        failures = 0
    }
}
