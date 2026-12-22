package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Keys
import dev.pelotasplus.ugh.rules.Lockstep
import dev.pelotasplus.ugh.rules.Together
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TogetherTest {
    private val data = Original.game
    private val rainy = data.teamLevels.indexOfFirst { it.wind != 0 }

    /** One of the phones; their clocks differ. */
    private inner class Phone(val me: Int, level: Int, val random: Random = Random(me)) {
        val storage = MapStorage("settings" to "HARD 2 5 0")
        val pair = Friends.Plays("SAM", me, Together(level, Difficulty.EASY, seed = 77), 4)
        val game = Game(data, clockSeconds = { 10 * me }, storage = storage).also { it.join(pair) }
        val lockstep = Lockstep(me)
        val inbox = mutableListOf<ByteArray>()
        val sums = mutableListOf<Int>()
        val lives = mutableSetOf<Int>()
        var attempts = 0
        private var keys = Keys.NONE

        fun step() {
            val hadWorld = game.world != null
            game.step(lockstep.step(::press) ?: return)
            sums += game.checksum
            if (game.pair == null) game.join(pair)
            game.world?.let { lives += it.lives }
            if (!hadWorld && game.world != null) attempts++
        }

        private fun press(): Input {
            if (random.nextInt(12) == 0) keys = Keys(random.nextInt(5) < 3, random.nextInt(8) == 0, random.nextInt(4) == 0, random.nextInt(4) == 0, random.nextInt(9) == 0)
            return Input(listOf(keys), anyKey = random.nextInt(150) == 0, pause = random.nextInt(900) == 0)
        }
    }

    @Test
    fun bothPhonesStayEqualThroughWholeGames() {
        assertTrue(rainy >= 0)
        val random = Random(5)
        val phones = List(2) { Phone(it, rainy) }
        var rounds = 0
        while (phones.any { it.sums.size < 20_000 }) {
            check(++rounds < 400_000) { "stuck" }
            for (p in phones) {
                if (random.nextInt(5) > 0) p.step()
                phones[1 - p.me].inbox += p.lockstep.message()
                if (random.nextInt(3) > 0) p.inbox.removeAt(random.nextInt(p.inbox.size).takeIf { p.inbox.size > 0 } ?: continue).let(p.lockstep::receive)
                if (p.inbox.size > 10) p.inbox.clear()
            }
        }
        assertEquals(phones[0].sums.take(20_000), phones[1].sums.take(20_000))
        assertTrue(phones[0].sums.toSet().size > 5_000, "something went on")
        assertEquals(setOf(1, 2, 3), phones[0].lives)
        assertTrue(phones[0].attempts > 3, "and again after the last life")
    }

    @Test
    fun checksumNoticesOneDifferentKey() {
        fun played(keys: Keys): Game = Game(data).also { game ->
            game.join(Friends.Plays("SAM", 0, Together(0, Difficulty.EASY, 1), 4))
            repeat(200) { game.step(Input()) }
            game.step(Input(anyKey = true))
            while (game.world == null) game.step(Input())
            repeat(150) { game.step(Input()) }
            game.step(Input(listOf(Keys.NONE, keys)))
        }
        assertEquals(played(Keys.NONE).checksum, played(Keys.NONE).checksum)
        assertNotEquals(played(Keys.NONE).checksum, played(Keys(left = true)).checksum)
    }

    @Test
    fun playsTheAgreedLevelAndRemembersOnlyTheNext() {
        val phone = Phone(0, level = 3)
        repeat(200) { phone.game.step(Input()) }
        phone.game.step(Input(anyKey = true))
        while (phone.game.world == null) phone.game.step(Input())
        val world = assertNotNull(phone.game.world)
        assertEquals(data.teamLevels[3], world.level)
        assertEquals(2, world.crafts.size)
        world.isCleared = true
        world.endAttempt()
        while (phone.game.world != null) phone.game.step(Input())
        repeat(200) { phone.game.step(Input()) }
        assertEquals(mapOf("settings" to "HARD 2 5 4"), phone.storage.texts)
    }
}
