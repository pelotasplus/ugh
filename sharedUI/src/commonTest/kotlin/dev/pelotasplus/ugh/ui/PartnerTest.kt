package dev.pelotasplus.ugh.ui

import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Keys
import dev.pelotasplus.ugh.rules.Together
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartnerTest {
    private val frame = 16_666_667L

    private fun partner(me: Int, send: (ByteArray) -> Unit) = Partner(Friends.Plays("SAM", me, Together(0, Difficulty.EASY, 1), 4), send)

    /** Plays [frames]; messages take [late] frames and get lost in [gap]. Returns the troubles seen, too. */
    private fun play(frames: Int, late: Int, gap: IntRange = IntRange.EMPTY, sum: (player: Int, step: Int) -> Int = { _, s -> s }): Pair<List<Partner>, Set<String?>> {
        val mail = List(2) { mutableListOf<Pair<Int, ByteArray>>() }
        val troubles = mutableSetOf<String?>()
        var now = 0
        val phones = List(2) { i -> partner(i) { if (now !in gap) mail[1 - i] += now + late to it } }
        val keys = List(2) { mutableListOf<List<Keys>>() }
        repeat(frames) { f ->
            now = f
            for (i in 0..1) {
                while (mail[i].firstOrNull()?.let { it.first <= f } == true) phones[i].receive(mail[i].removeAt(0).second)
                phones[i].step { Input(listOf(Keys(left = (f + i) % 3 == 0))) }?.let {
                    keys[i] += it.keys
                    phones[i].played(sum(i, keys[i].size))
                }
                phones[i].onFrame(f * frame)
                troubles += phones[i].trouble
            }
        }
        val both = minOf(keys[0].size, keys[1].size)
        assertTrue(both > frames / 4, "$both of $frames")
        assertEquals(keys[0].take(both), keys[1].take(both))
        return phones to troubles
    }

    @Test
    fun staysInStep() {
        for (late in listOf(2, 9)) assertEquals(setOf<String?>(null), play(600, late).second)
    }

    @Test
    fun waitsForTheOtherAndGoesOn() {
        val (phones, troubles) = play(900, late = 2, gap = 200..400)
        assertEquals(setOf(null, "WAITING FOR SAM..."), troubles)
        for (p in phones) assertNull(p.trouble)
    }

    @Test
    fun stopsWhenTheGamesDiffer() {
        for (p in play(600, late = 2) { player, step -> if (step > 300) player else step }.first) assertTrue(p.isDifferent && p.trouble != null)
    }

    @Test
    fun ignoresGarbage() {
        val p = partner(0) {}
        for (m in listOf("", "S12", "K", "Z")) p.receive(m.encodeToByteArray())
        assertFalse(p.isDifferent)
    }
}
