package dev.pelotasplus.ugh

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.audio.SoundEngine
import dev.pelotasplus.ugh.data.SoundId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The engine against the original's driver: random overlapping sounds, recorded by `tools/adlx.py driver`. */
class DriverTest {
    @Test
    fun first() = replay("sound/driver-1")

    @Test
    fun second() = replay("sound/driver-2")

    private fun replay(name: String) {
        val engine = SoundEngine(Original.game.sounds)
        var compared = 0
        for ((i, line) in Original.json(name).jsonArray.withIndex()) {
            val o = line.jsonObject
            val memory = Memory(o.getValue("memory").jsonPrimitive.content)
            val call = o.getValue("call").jsonPrimitive.content
            fun tick(name: String) = o.getValue(name).jsonPrimitive.long
            val at = tick("tick")
            if (i == 0) engine.tick = at // it ran before
            while (engine.tick < at) engine.tick()
            fun id() = o.getValue("segment").jsonPrimitive.int.let { s -> SoundId.entries.first { it.segment == s } }
            when (call) {
                "start", "music" -> engine.post(SoundCue.Start(id()))
                "stop" -> engine.effects[o.getValue("slot").jsonPrimitive.int - 8]?.let { engine.post(SoundCue.Stop(it.id)) }
                "fade" -> {
                    val music = engine.music != null
                    engine.post(SoundCue.FadeOut)
                    while (engine.isFading) engine.next()
                    // Before it, the original spends a few ticks on stopping the effects.
                    val end = tick("back")
                    assertTrue(!music || end - engine.tick in -2..40, "$name $i: fade ended at ${engine.tick}, expected $end")
                    engine.tick = end
                }
            }
            // Moving other effects' notes lets the timer in again, so a new one starts some ticks into the call.
            fun startLate() {
                val slot = o["result"]?.jsonPrimitive?.int?.minus(8) ?: return
                val stream = engine.effects.getOrNull(slot) ?: return
                val late = memory.due(slot + 8) - stream.due
                if (call == "start" && late in 1..tick("back") - at + 1) stream.due += late
            }
            startLate()
            if (call != "look") while (engine.tick < tick("end")) engine.tick()
            startLate()
            assertEquals(memory.describe(), engine.describe(), "$name $i $call at ${engine.tick} ${o["segment"]?.jsonPrimitive?.contentOrNull}")
            compared++
        }
        println("$name: $compared states equal")
    }

    private fun SoundEngine.describe() = buildString {
        val music = music
        append("music ${music?.id?.segment} due ${music?.due}\n")
        effects.forEachIndexed { i, e -> if (e != null) append("slot $i ${e.id.segment} base ${e.base} due ${e.due}\n") }
        val used = effects.sumOf { it?.sound?.channels ?: 0 }
        val channels = music?.sound?.channels ?: 0
        for (c in 0 until 9) if (c >= 9 - used || c < channels) append("voice $c ${voices[c].describe()}\n")
        for (c in 9 - used until channels) append("hidden $c ${hidden[c].describe()}\n")
    }

    private fun SoundEngine.Voice.describe() =
        "${patch.joinToString("") { "%02x".format(it) }} volume $volume master $master note ${"%04x".format(note)}"

    /** The driver's data segment, from 0140. */
    private class Memory(hex: String) {
        private val bytes = hex.chunked(2).map { it.toInt(16) }
        fun u16(at: Int) = bytes[at - 0x140] or (bytes[at - 0x140 + 1] shl 8)
        fun u32(at: Int) = u16(at) + (u16(at + 2).toLong() shl 16)
        private fun active(slot: Int) = u16(42 * slot + 0x3C) and 1 != 0
        private fun segment(slot: Int) = u16(42 * slot + 0x26) - 0x17E
        fun due(slot: Int) = u32(42 * slot + 0x32)
        private fun voice(at: Int) = (0..10).joinToString("") { "%02x".format(bytes[at - 0x140 + it]) } +
            " volume ${u16(at + 14)} master ${u16(at + 12)} note ${"%04x".format(u16(at + 18))}"

        fun describe() = buildString {
            val music = active(12)
            append("music ${if (music) segment(12) else null} due ${if (music) due(12) else null}\n")
            for (s in 8..11) if (active(s)) append("slot ${s - 8} ${segment(s)} base ${u16(42 * s + 0x38)} due ${due(s)}\n")
            val used = u16(0x26C)
            val channels = if (music) u16(42 * 12 + 0x36) else 0
            for (c in 0 until 9) if (c >= 9 - used || c < channels) append("voice $c ${voice(0x278 + 20 * c)}\n")
            for (c in 9 - used until channels) append("hidden $c ${voice(0x32C + 20 * c)}\n")
        }
    }
}
