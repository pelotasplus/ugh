package dev.pelotasplus.ugh.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Samples of an [engine] at the device's [rate], from -1 to 1. */
class SoundRenderer(val engine: SoundEngine, rate: Int) {
    private val step = Opl2.RATE.toDouble() / rate
    private val filter = Array(PHASES) { kernel(it.toDouble() / PHASES, minOf(1.0, 1 / step) * 0.95) }
    private val history = FloatArray(TAPS)
    private var newest = 0
    private var position = 0.0

    fun next(): Float {
        position += step
        while (position >= 1) {
            position -= 1
            newest = (newest + 1) % TAPS
            history[newest] = engine.next() * GAIN
        }
        val taps = filter[(position * PHASES).toInt()]
        var sum = 0f
        var at = newest
        for (i in 0 until TAPS) {
            sum += history[at] * taps[i]
            at = if (at == 0) TAPS - 1 else at - 1
        }
        return sum.coerceIn(-1f, 1f)
    }

    private companion object {
        const val TAPS = 16
        const val PHASES = 256

        /** The chip is quiet: +24 dB, the level Alek approved for the export. */
        const val GAIN = 15.85f / 32768

        /** Windowed sinc; tap i is the sample i before the newest. */
        fun kernel(phase: Double, cutoff: Double): FloatArray {
            val taps = DoubleArray(TAPS) { i ->
                val x = i + phase - TAPS / 2
                val sinc = if (x == 0.0) cutoff else sin(PI * cutoff * x) / (PI * x)
                sinc * (0.5 + 0.5 * cos(2 * PI * x / (TAPS + 1)))
            }
            val sum = taps.sum()
            return FloatArray(TAPS) { (taps[it] / sum).toFloat() }
        }
    }
}
