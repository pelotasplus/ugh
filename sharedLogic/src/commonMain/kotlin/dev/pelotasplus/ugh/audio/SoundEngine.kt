package dev.pelotasplus.ugh.audio

import dev.pelotasplus.ugh.data.Sound
import dev.pelotasplus.ugh.data.SoundEvent
import dev.pelotasplus.ugh.data.SoundId

private const val CHANNELS = 9
private const val SLOTS = 4
private const val TIMER_HZ = 1_193_182L
private const val FADE_DIVISOR = 0x1D1EBL // 10 Hz
private const val SAME_SPEED = 0x100

/** What the game wants to hear. */
sealed interface SoundCue {
    data class Start(val id: SoundId) : SoundCue
    data class Stop(val id: SoundId) : SoundCue

    /** All effects at once, the music within 1.8 s. */
    data object FadeOut : SoundCue
}

/**
 * The original's sound driver (ugh.chani, THE SOUND): one music and up to four
 * effects share the nine channels. An effect takes the topmost free ones; the
 * music goes on silently there and gets them back afterwards.
 *
 * Not thread safe: whoever renders on another thread must lock around it.
 */
class SoundEngine(private val sounds: Map<SoundId, Sound>, private val chip: Opl2 = Opl2()) {
    /** What the driver knows about a channel: enough to set the chip up again. */
    internal class Voice {
        var patch = ByteArray(11)
        var volume = 0
        var master = 0
        var note = 0

        fun copyFrom(v: Voice) {
            patch = v.patch
            volume = v.volume
            master = v.master
            note = v.note
        }
    }

    internal class Stream(val id: SoundId, val sound: Sound, var due: Long) {
        var at = 0

        /** First channel, and ticks of the running timer per own tick, in 1/256. */
        var base = 0
        var speed = SAME_SPEED
    }

    /** As on the chip, and the music's own idea of the channels that effects have taken. */
    internal val voices = List(CHANNELS) { Voice() }
    internal val hidden = List(CHANNELS) { Voice() }
    internal var music: Stream? = null
    internal val effects = arrayOfNulls<Stream>(SLOTS)
    internal var tick = 0L

    /** After a fade the music runs on, silently, until the next one starts. */
    private var isMusicOn = false
    private var musicMaster = 0
    private var taken = 0
    private var timer = 0x1843
    private var tempo = 0 // of the last music, 0 before there was any
    private var tickPhase = 0L

    private var fadeStep = -1 // no fade
    private var fadeFrom = 0
    private var fadePhase = 0L
    private val waiting = ArrayDeque<SoundCue>()

    val isFading get() = fadeStep >= 0

    init {
        for (c in 0 until CHANNELS) mute(c)
    }

    /** During a fade everything waits for its end, as the original does. */
    fun post(cue: SoundCue) {
        if (isFading) waiting += cue else handle(cue)
    }

    /** Next sample at [Opl2.RATE] Hz. */
    fun next(): Int {
        tickPhase += TIMER_HZ
        while (tickPhase >= timer.toLong() * Opl2.RATE) {
            tickPhase -= timer.toLong() * Opl2.RATE
            tick()
        }
        if (isFading) {
            fadePhase += TIMER_HZ
            if (fadePhase >= FADE_DIVISOR * Opl2.RATE) {
                fadePhase -= FADE_DIVISOR * Opl2.RATE
                fade()
            }
        }
        return chip.next()
    }

    internal fun tick() {
        tick++
        music?.let { if (tick >= it.due) stepMusic(it) }
        for (slot in effects.indices) effects[slot]?.let { if (tick >= it.due) stepEffect(it, slot) }
    }

    private fun handle(cue: SoundCue) {
        when (cue) {
            is SoundCue.Start -> if (cue.id.isMusic) startMusic(cue.id) else startEffect(cue.id)
            is SoundCue.Stop -> effects.indexOfFirst { it?.id == cue.id }.let { if (it >= 0) stopEffect(it) }
            SoundCue.FadeOut -> {
                for (slot in effects.indices) stopEffect(slot)
                if (isMusicOn) {
                    fadeFrom = musicMaster
                    fadeStep = 0
                    fadePhase = 0
                }
            }
        }
    }

    // ---- music

    private fun startMusic(id: SoundId) {
        val stream = Stream(id, sounds.getValue(id), tick + START_DELAY)
        music = stream
        isMusicOn = true
        musicMaster = id.masterVolume
        for (c in 0 until stream.sound.channels) {
            hidden[c].copyFrom(voices[c])
            mute(c)
            release(c)
            voices[c].master = musicMaster
        }
        applyMusicVolume()
    }

    private fun stepMusic(m: Stream) {
        val free = CHANNELS - taken
        while (true) {
            when (val e = m.sound.events.getOrNull(m.at++)) {
                null -> {
                    m.at = 0
                    m.due = tick
                    return
                }
                is SoundEvent.Wait -> {
                    m.due += e.ticks
                    return
                }
                is SoundEvent.NoteOn -> if (e.channel < free) play(e.channel, e.value) else hidden[e.channel].note = e.value
                is SoundEvent.NoteOff ->
                    if (e.channel < free) release(e.channel) else hidden[e.channel].run { note = note and WRONG_KEY_OFF }
                is SoundEvent.Volume -> if (e.channel < free) setVolume(e.channel, e.volume)
                else if (e.channel < CHANNELS) hidden[e.channel].volume = e.volume
                is SoundEvent.Patch -> if (e.channel < free) load(e.channel, e.registers) else hidden[e.channel].patch = e.registers
                is SoundEvent.Tempo -> {
                    tempo = e.divisor
                    timer = e.divisor
                }
            }
        }
    }

    private fun applyMusicVolume() {
        for (c in 0 until (music ?: return).sound.channels) {
            if (c < CHANNELS - taken) setMaster(c, musicMaster) else hidden[c].master = musicMaster
        }
    }

    private fun fade() {
        if (++fadeStep <= FADE_STEPS) {
            musicMaster = fadeFrom - fadeFrom * fadeStep / FADE_STEPS
            applyMusicVolume()
            return
        }
        fadeStep = -1
        isMusicOn = false
        while (!isFading) handle(waiting.removeFirstOrNull() ?: break)
    }

    // ---- effects

    private fun startEffect(id: SoundId) {
        val sound = sounds.getValue(id)
        // With all four busy the original always gives up the first.
        val slot = effects.indexOf(null).coerceAtLeast(0)
        stopEffect(slot)
        if (taken + sound.channels > CHANNELS) return
        taken += sound.channels
        val stream = Stream(id, sound, tick + START_DELAY).apply { base = CHANNELS - taken }
        for (c in stream.base until stream.base + sound.channels) {
            if (c < musicChannels) hidden[c].run {
                copyFrom(voices[c])
                master = musicMaster
            }
            mute(c)
            release(c)
            voices[c].master = id.masterVolume
        }
        effects[slot] = stream
    }

    private fun stepEffect(e: Stream, slot: Int) {
        while (true) {
            when (val event = e.sound.events.getOrNull(e.at++)) {
                null -> {
                    if (e.id.loops) e.at = 0 else stopEffect(slot)
                    return
                }
                is SoundEvent.Wait -> {
                    e.due += event.ticks * e.speed shr 8
                    return
                }
                is SoundEvent.NoteOn -> play(e.base + event.channel, event.value)
                is SoundEvent.NoteOff -> release(e.base + event.channel)
                is SoundEvent.Volume -> if (e.base + event.channel < CHANNELS) setVolume(e.base + event.channel, event.volume)
                is SoundEvent.Patch -> load(e.base + event.channel, event.registers)
                is SoundEvent.Tempo ->
                    if (!isMusicOn && tempo == 0) {
                        tempo = event.divisor
                        timer = event.divisor
                    } else {
                        e.speed = (event.divisor shl 8) / tempo
                    }
            }
        }
    }

    /** Keeps the taken channels together at the top: effects below move up into the gap. */
    private fun stopEffect(slot: Int) {
        val ended = effects[slot] ?: return
        effects[slot] = null
        val count = ended.sound.channels
        val lowest = CHANNELS - taken
        for (c in ended.base until ended.base + count) release(c)
        taken -= count
        for (e in effects) if (e != null && e.base < ended.base) e.base += count
        for (c in ended.base + count - 1 downTo lowest + count) {
            voices[c].copyFrom(voices[c - count])
            restore(c)
        }
        for (c in lowest until lowest + count) {
            if (c < musicChannels) {
                voices[c].copyFrom(hidden[c])
                voices[c].master = musicMaster
                restore(c)
            } else {
                release(c)
                mute(c)
            }
        }
    }

    private val musicChannels get() = music?.sound?.channels ?: 0

    // ---- the chip

    private fun restore(c: Int) {
        val note = voices[c].note
        release(c)
        load(c, voices[c].patch)
        play(c, note)
    }

    private fun play(c: Int, note: Int) {
        voices[c].note = note
        chip.write(0xA0 + c, note and 0xFF)
        chip.write(0xB0 + c, note shr 8)
    }

    private fun release(c: Int) {
        voices[c].run { note = note and KEY_OFF }
        chip.write(0xB0 + c, voices[c].note shr 8)
    }

    private fun load(c: Int, patch: ByteArray) {
        voices[c].patch = patch
        val o = OPERATOR[c]
        for (i in 0..4) {
            val quiet = if (i == 1) 0x3F else 0 // until the volume is set, or it clicks
            chip.write(PATCH_REGISTERS[i] + o, u8(patch, i) or if (u8(patch, 10) and 1 != 0) quiet else 0)
            chip.write(PATCH_REGISTERS[i] + o + 3, u8(patch, 5 + i) or quiet)
        }
        chip.write(0xC0 + c, u8(patch, 10))
        setLevels(c)
    }

    private fun setVolume(c: Int, volume: Int) {
        voices[c].volume = volume
        setLevels(c)
    }

    private fun setMaster(c: Int, master: Int) {
        voices[c].master = master
        setLevels(c)
    }

    private fun mute(c: Int) = setMaster(c, 0)

    private fun setLevels(c: Int) = voices[c].run {
        fun scaled(level: Int) = 63 - (((63 - (level and 63)) * volume shr 8) * master shr 8) or (level and 0xC0)
        chip.write(0x43 + OPERATOR[c], scaled(u8(patch, 6)))
        if (u8(patch, 10) and 1 != 0) chip.write(0x40 + OPERATOR[c], scaled(u8(patch, 1)))
    }

    private fun u8(bytes: ByteArray, i: Int) = bytes[i].toInt() and 0xFF

    private companion object {
        const val START_DELAY = 3
        const val FADE_STEPS = 17
        const val KEY_OFF = 0xDFFF

        /** The original's slip: a hidden note never ends, so it sounds again when the effect is over. */
        const val WRONG_KEY_OFF = 0xFFDF
        val OPERATOR = intArrayOf(0, 1, 2, 8, 9, 10, 16, 17, 18)
        val PATCH_REGISTERS = intArrayOf(0x20, 0x40, 0x60, 0x80, 0xE0)
    }
}
