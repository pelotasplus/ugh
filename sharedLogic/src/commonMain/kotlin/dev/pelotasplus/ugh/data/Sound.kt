package dev.pelotasplus.ugh.data

enum class SoundId(internal val segment: Int, val masterVolume: Int, val loops: Boolean = false) {
    MUSIC_TITLE(0x3637, 0xA5, true),
    MUSIC_GAME(0x3444, 0xA5, true),
    MUSIC_ENDING(0x3279, 0xA5, true),
    JINGLE_GET_READY(0x3629, 0xE1),
    JINGLE_GAME_OVER(0x326B, 0xE1),
    FLYER_WARNING(0x325B, 0xFF),
    FLYER_WINGS(0x3260, 0xFF, true),
    BLOWER(0x3265, 0xFF),
    ITEM(0x3274, 0xFF),
    STONE(0x3632, 0xFF);

    /** Only one plays at a time; the others are effects. */
    val isMusic get() = this == MUSIC_TITLE || this == MUSIC_GAME || this == MUSIC_ENDING
}

/** AdLib (OPL2) instructions, not samples. */
class Sound(val channels: Int, val events: List<SoundEvent>)

sealed interface SoundEvent {
    data class Wait(val ticks: Int) : SoundEvent

    /** Registers A0+c (low byte) and B0+c (high byte). */
    data class NoteOn(val channel: Int, val value: Int) : SoundEvent
    data class NoteOff(val channel: Int) : SoundEvent
    data class Volume(val channel: Int, val volume: Int) : SoundEvent

    /** 11 bytes: 20 40 60 80 E0 of the modulator, the same of the carrier, C0. */
    class Patch(val channel: Int, val registers: ByteArray) : SoundEvent

    /** Length of a tick in 1/1193182 s. */
    data class Tempo(val divisor: Int) : SoundEvent
}

/** One ADLX block; [block] starts at its "ADLX". */
internal fun parseSound(block: Bytes): Sound {
    if (block.ascii(0, 4) != "ADLX" || block.ascii(0x22, 4) != "TRCK") throw ImportException("A sound is missing.")
    val events = mutableListOf<SoundEvent>()
    var p = 0x2A
    while (true) {
        val c = block.u8(p++)
        val channel = c and 15
        val melodic = channel < 9
        when (c shr 4) {
            in 8..15 -> events += SoundEvent.Wait(c and 0x7F)
            0 -> events += SoundEvent.Wait(((channel shl 8 or block.u8(p++)) shl 7) and 0xFFFF)
            1 -> if (melodic) {
                events += SoundEvent.NoteOn(channel, block.u16(p))
                p += 2
            }
            2 -> if (melodic) events += SoundEvent.NoteOff(channel)
            3 -> events += SoundEvent.Volume(channel, block.u8(p++))
            4 -> if (melodic) {
                events += SoundEvent.Patch(channel, block.copy(p, 11))
                p += 11
            }
            6 -> {
                events += SoundEvent.Tempo(block.be16(p))
                p += 2
            }
            7 -> {
                if (channel == 7) return Sound(block.u16(0x12), events)
                p += if (channel == 0) 2 else 1 + block.u8(p) // meta data, never played
            }
        }
    }
}
