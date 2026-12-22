package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Keys
import dev.pelotasplus.ugh.rules.Lockstep
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class LockstepTest {
    private val up = Input(listOf(Keys(up = true)))
    private val fire = Input(listOf(Keys(fire = true)), anyKey = true)

    private fun Input.asText() = keys.joinToString { k -> listOf(k.up, k.down, k.left, k.right, k.fire).joinToString("") { if (it) "1" else "0" } } +
        " $anyKey $pause $quit"

    @Test
    fun keysCountAfterTheDelayOnBothSides() {
        val a = Lockstep(me = 0, delay = 2)
        val b = Lockstep(me = 1, delay = 2)
        val seen = List(3) {
            val ours = assertNotNull(a.step { if (it == 0) up else Input() })
            val theirs = assertNotNull(b.step { if (it == 0) fire else Input() })
            a.receive(b.message())
            b.receive(a.message())
            assertEquals(ours.asText(), theirs.asText())
            ours
        }
        assertEquals(listOf(Keys.NONE, Keys.NONE), seen[0].keys)
        assertEquals(listOf(Keys.NONE, Keys.NONE), seen[1].keys)
        assertEquals(listOf(Keys(up = true), Keys(fire = true)), seen[2].keys)
        assertTrue(seen[2].anyKey)
    }

    @Test
    fun waitsForTheOtherAndAsksNoKeysMeanwhile() {
        val a = Lockstep(me = 0, delay = 3)
        val b = Lockstep(me = 1, delay = 3)
        repeat(3) { assertNotNull(a.step { up }) }
        assertNull(a.step { fail("nothing to ask for") })
        assertEquals(3, a.steps)
        assertNotNull(b.step { fire })
        a.receive(b.message())
        assertEquals(1, a.spare)
        assertNotNull(a.step { up })
        assertNull(a.step { fail("nothing to ask for") })
    }

    @Test
    fun survivesLostRepeatedAndReorderedMessages() {
        val random = Random(1)
        val sides = List(2) { Lockstep(me = it, delay = 4) }
        val pressed = List(2) { mutableListOf<Keys>() }
        val played = List(2) { mutableListOf<String>() }
        val keys = List(2) { mutableListOf<List<Keys>>() }
        val onTheWay = List(2) { mutableListOf<ByteArray>() } // to each side
        var rounds = 0
        while (played.any { it.size < 5000 }) {
            check(++rounds < 200_000) { "stuck at ${sides.map { it.steps }}" }
            for (i in 0..1) {
                if (random.nextInt(4) > 0) sides[i].step {
                    val k = Keys(random.nextBoolean(), random.nextBoolean(), random.nextBoolean(), random.nextBoolean(), random.nextBoolean())
                    pressed[i] += k
                    Input(listOf(k), random.nextBoolean(), random.nextBoolean(), random.nextBoolean())
                }?.let {
                    played[i] += it.asText()
                    keys[i] += it.keys
                }
                onTheWay[1 - i] += sides[i].message()
                val inbox = onTheWay[i]
                repeat(random.nextInt(3)) {
                    if (inbox.isNotEmpty()) when (random.nextInt(4)) {
                        0 -> inbox.removeAt(random.nextInt(inbox.size)) // lost
                        1 -> sides[i].receive(inbox.random(random)) // and once more later
                        else -> sides[i].receive(inbox.removeAt(random.nextInt(inbox.size)))
                    }
                }
                if (inbox.size > 20) inbox.clear() // the connection broke
            }
        }
        assertEquals(played[0].take(5000), played[1].take(5000))
        for (i in 0..1) assertEquals(pressed[i].take(4996), keys[0].map { it[i] }.subList(4, 5000), "player $i")
    }

    @Test
    fun ignoresGarbage() {
        val a = Lockstep(me = 0, delay = 1)
        val b = Lockstep(me = 1, delay = 1)
        assertNotNull(b.step { up })
        val good = b.message()
        val wrongKind = good.copyOf().also { it[0] = 'X'.code.toByte() }
        val gap = good.copyOf().also { it[8] = 9 }
        val negative = good.copyOf().also { it[5] = -1 }
        val confirmsTooMuch = good.copyOf().also { it[1] = 1 }
        for (bad in listOf(ByteArray(0), byteArrayOf(75), good.copyOf(8), wrongKind, gap, negative, confirmsTooMuch)) a.receive(bad)
        assertEquals(1, a.spare)
        a.receive(good)
        assertEquals(2, a.spare)
    }
}
