package dev.pelotasplus.ugh.ui

private const val SECOND = 1_000_000_000L

/** Turns display frames of any rate into [rate] steps a second. After a stall it drops what exceeds [maxSteps]. */
class StepClock(private val rate: Int, private val maxSteps: Int = 8) {
    private var last = -1L
    private var due = 0L // in 1/(rate * SECOND) s

    /** Steps to take at the time [nanos]. */
    fun advance(nanos: Long): Int {
        val passed = if (last < 0) 0 else (nanos - last).coerceIn(0, SECOND)
        last = nanos
        due += passed * rate
        val steps = due / SECOND
        due %= SECOND
        return minOf(steps, maxSteps.toLong()).toInt()
    }

    /** Forgets the time until the next [advance]. */
    fun reset() {
        last = -1
        due = 0
    }
}
