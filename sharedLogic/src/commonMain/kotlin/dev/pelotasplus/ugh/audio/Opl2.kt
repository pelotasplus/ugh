package dev.pelotasplus.ugh.audio

import kotlin.math.PI
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The AdLib's Yamaha YM3812 (OPL2): nine channels of two operators. Leaves out
 * what the game never uses: drum mode, timers, deep tremolo and vibrato, and
 * the keyboard split.
 *
 * Works with the chip's own integers, so the result equals the Nuked OPL3
 * emulator sample for sample (see SoundTest).
 */
class Opl2 {
    private val operators = Array(18) { Operator() }
    private val channels = Array(9) { Channel(operators[2 * it], operators[2 * it + 1]) }

    private var clock = 0
    private var tremoloAt = 0
    private var tremolo = 0
    private var vibratoAt = 0

    // The envelopes' common clock runs at half speed.
    private var envelopeClock = 0L
    private var envelopeOdd = 0
    private var envelopeStep = 0
    private var envelopeQuarter = 0

    fun write(register: Int, value: Int) {
        val low = register and 0x1F
        when (register and 0xE0) {
            0x20 -> operator(low)?.run {
                tremolo = value and 0x80 != 0
                vibrato = value and 0x40 != 0
                sustains = value and 0x20 != 0
                fastScaling = value and 0x10 != 0
                multiplier = MULTIPLIERS[value and 15]
            }
            0x40 -> operator(low)?.run {
                scaling = SCALING_SHIFT[value shr 6]
                level = value and 0x3F
            }
            0x60 -> operator(low)?.run {
                attack = value shr 4 and 15
                decay = value and 15
            }
            0x80 -> operator(low)?.run {
                sustain = (value shr 4 and 15).let { if (it == 15) 31 else it }
                release = value and 15
            }
            0xA0 -> if (low < 9) {
                channels[low].run { tune(frequency and 0x300 or (value and 0xFF), octave) }
            } else if (low - 0x10 in 0..8) {
                channels[low - 0x10].run {
                    tune((value and 3 shl 8) or (frequency and 0xFF), value shr 2 and 7)
                    val on = value and 0x20 != 0
                    modulator.keyOn = on
                    carrier.keyOn = on
                }
            }
            0xC0 -> if (low < 9) channels[low].run {
                feedback = value shr 1 and 7
                additive = value and 1 != 0
            }
            0xE0 -> operator(low)?.run { waveform = value and 3 }
        }
    }

    /** The next sample at [RATE] Hz. One operator reaches about ±4084. */
    fun next(): Int {
        var sum = 0
        for (channel in channels) sum += channel.next()
        advanceClocks()
        return sum
    }

    private fun operator(register: Int): Operator? {
        val column = register and 7
        if (register >= 24 || column > 5) return null
        val channel = register / 8 * 3 + column % 3
        return operators[2 * channel + column / 3]
    }

    private fun advanceClocks() {
        if (clock and 0x3F == 0x3F) {
            tremoloAt = (tremoloAt + 1) % 210
            tremolo = (if (tremoloAt < 105) tremoloAt else 210 - tremoloAt) shr 4
        }
        if (clock and 0x3FF == 0x3FF) vibratoAt = vibratoAt + 1 and 7
        clock++
        if (envelopeOdd == 1) {
            val zeros = envelopeClock.countTrailingZeroBits()
            envelopeStep = if (zeros > 12) 0 else zeros + 1
            envelopeQuarter = (envelopeClock and 3).toInt()
            envelopeClock++
        }
        envelopeOdd = envelopeOdd xor 1
    }

    private inner class Channel(val modulator: Operator, val carrier: Operator) {
        var frequency = 0
        var octave = 0
        var feedback = 0
        var additive = false

        fun tune(frequency: Int, octave: Int) {
            this.frequency = frequency
            this.octave = octave
            modulator.tune(frequency, octave)
            carrier.tune(frequency, octave)
        }

        fun next(): Int {
            val echo = if (feedback == 0) 0 else (modulator.out + modulator.previous) shr (9 - feedback)
            modulator.next(echo)
            carrier.next(if (additive) 0 else modulator.out)
            return if (additive) modulator.out + carrier.out else carrier.out
        }
    }

    private enum class Stage { ATTACK, DECAY, SUSTAIN, RELEASE }

    private inner class Operator {
        var tremolo = false
        var vibrato = false
        var sustains = false
        var fastScaling = false
        var multiplier = 1
        var scaling = SCALING_SHIFT[0]
        var level = 0
        var attack = 0
        var decay = 0
        var sustain = 0
        var release = 0
        var waveform = 0
        var keyOn = false

        var out = 0
        var previous = 0

        private var frequency = 0
        private var octave = 0
        private var keyCode = 0
        private var keyScale = 0
        private var phase = 0
        private var stage = Stage.RELEASE
        private var attenuation = SILENT // 0 is loudest

        fun tune(frequency: Int, octave: Int) {
            this.frequency = frequency
            this.octave = octave
            keyCode = (octave shl 1) or (frequency shr 9)
            keyScale = maxOf((KEY_SCALE[frequency shr 6] shl 2) - (8 - octave shl 5), 0)
        }

        fun next(modulation: Int) {
            previous = out
            val volume = attenuation + (level shl 2) + (keyScale shr scaling) + if (tremolo) this@Opl2.tremolo else 0
            val restart = stepEnvelope()
            val angle = (phase ushr 9) + modulation
            if (restart) phase = 0
            phase = phase + (step() * multiplier shr 1) and 0x7FFFF
            out = wave(angle and 0x3FF, volume)
        }

        private fun step(): Int {
            var f = frequency
            if (vibrato && vibratoAt and 3 != 0) {
                val swing = (f shr 7 and 7 shr (vibratoAt and 1)) shr 1
                f += if (vibratoAt and 4 != 0) -swing else swing
            }
            return f shl octave shr 1
        }

        /** Returns whether a new note starts now. */
        private fun stepEnvelope(): Boolean {
            val restart = keyOn && stage == Stage.RELEASE
            val speed = when {
                restart || stage == Stage.ATTACK -> attack
                stage == Stage.DECAY -> decay
                stage == Stage.SUSTAIN && sustains -> 0
                else -> release
            }
            val rate = (speed shl 2) + if (fastScaling) keyCode else keyCode shr 2
            val coarse = minOf(rate shr 2, 15)
            val shift = if (speed == 0) 0 else envelopeShift(coarse, rate and 3)
            val nearlySilent = attenuation and 0x1F8 == 0x1F8

            var next = attenuation
            if (restart && coarse == 15) next = 0
            if (stage != Stage.ATTACK && !restart && nearlySilent) next = SILENT
            val falling = if (!restart && !nearlySilent && shift > 0) 1 shl (shift - 1) else 0
            when (stage) {
                Stage.ATTACK ->
                    if (attenuation == 0) stage = Stage.DECAY
                    else if (keyOn && shift > 0 && coarse != 15) next += attenuation.inv() shr (4 - shift)
                Stage.DECAY -> if (attenuation shr 4 == sustain) stage = Stage.SUSTAIN else next += falling
                Stage.SUSTAIN, Stage.RELEASE -> next += falling
            }
            attenuation = next and SILENT
            if (restart) stage = Stage.ATTACK
            if (!keyOn) stage = Stage.RELEASE
            return restart
        }

        private fun envelopeShift(coarse: Int, fine: Int): Int {
            if (coarse >= 12) {
                val shift = (coarse and 3) + FINE_STEPS[fine][envelopeQuarter]
                return if (shift and 4 != 0) 3 else if (shift == 0) envelopeOdd else shift
            }
            if (envelopeOdd == 0) return 0
            return when (coarse + envelopeStep) {
                12 -> 1
                13 -> fine shr 1 and 1
                14 -> fine and 1
                else -> 0
            }
        }

        private fun wave(angle: Int, volume: Int): Int {
            val second = angle and 0x200 != 0
            val falling = angle and 0x100 != 0
            val sine = LOG_SINE[(if (falling) angle.inv() else angle) and 0xFF]
            return when (waveform) {
                0 -> level(sine, volume).let { if (second) it.inv() else it }
                1 -> level(if (second) MUTE else sine, volume)
                2 -> level(sine, volume)
                else -> level(if (falling) MUTE else LOG_SINE[angle and 0xFF], volume)
            }
        }

        private fun level(logarithm: Int, volume: Int): Int {
            val total = minOf(logarithm + (volume shl 3), 0x1FFF)
            return EXPONENT[total and 0xFF] shr (total shr 8)
        }
    }

    companion object {
        const val RATE = 49_716

        private const val SILENT = 0x1FF
        private const val MUTE = 0x1000

        private val MULTIPLIERS = intArrayOf(1, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 20, 24, 24, 30, 30)
        private val SCALING_SHIFT = intArrayOf(8, 1, 2, 0)
        private val KEY_SCALE = intArrayOf(0, 32, 40, 45, 48, 51, 53, 55, 56, 58, 59, 60, 61, 62, 63, 64)
        private val FINE_STEPS = arrayOf(intArrayOf(0, 0, 0, 0), intArrayOf(1, 0, 0, 0), intArrayOf(1, 0, 1, 0), intArrayOf(1, 1, 1, 0))

        /** A quarter of a sine as -log2, and its way back; the chip has the same two tables in ROM. */
        private val LOG_SINE = IntArray(256) { (-log2(sin((it + 0.5) * PI / 512)) * 256).roundToInt() }
        private val EXPONENT = IntArray(256) { ((2.0.pow((255 - it) / 256.0) - 1) * 1024).roundToInt() + 1024 shl 1 }
    }
}
