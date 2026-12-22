package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Keys
import dev.pelotasplus.ugh.rules.World
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class SuperEasyTest {
    private fun world(d: Difficulty) = World(Original.game, Original.game.onePlayerLevels[0], difficulty = d)

    /** Climbs for so many frames, then lets go. */
    private fun crashes(d: Difficulty, climb: Int): Boolean {
        val world = world(d)
        repeat(600) {
            world.step(if (it < climb) Keys(up = true) else Keys.NONE)
            if (world.isOver) return true
        }
        return false
    }

    @Test
    fun survivesSomeFallsThatKillOnEasyButNotFromTheTop() {
        assertTrue(crashes(Difficulty.SUPER_EASY, 250))
        val climbs = 70..250 step 2
        val easy = climbs.filter { crashes(Difficulty.EASY, it) }
        val superEasy = climbs.filter { crashes(Difficulty.SUPER_EASY, it) }
        assertTrue(easy.containsAll(superEasy) && superEasy.size < easy.size, "$easy, $superEasy")
    }

    @Test
    fun fuelLastsTwiceAsLong() {
        val (easy, superEasy) = listOf(Difficulty.EASY, Difficulty.SUPER_EASY).map { d ->
            world(d).apply { repeat(400) { step(Keys.NONE) } }.let { World.FULL_TANK - it.fuel }
        }
        assertTrue(easy > 0)
        assertTrue(abs(easy - 2 * superEasy) <= 3, "$easy, $superEasy") // a frame more or less
    }
}
