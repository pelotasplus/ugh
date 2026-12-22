package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Keys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** From "get ready" to "bad luck". */
class GameTest {
    private val game = Game(Original.game, firstLevel = 0)
    private val none = Input()

    private fun step(frames: Int, input: Input = none) = repeat(frames) { game.step(input) }

    private fun until(limit: Int, input: Input = none, reached: () -> Boolean) {
        repeat(limit) { if (reached()) return else game.step(input) }
        assertTrue(reached(), "not within $limit frames")
    }

    private fun begin() {
        until(200) { game.brightness > 0 }
        step(1, Input(anyKey = true))
        until(100) { game.world != null }
    }

    @Test
    fun waitsForAKeyThenPlays() {
        step(500)
        assertNull(game.world)
        assertEquals(256, game.brightness)
        begin()
        until(200) { game.brightness == 256 }
        val craft = game.world!!.crafts[0]
        val y = craft.y
        step(60, Input(listOf(Keys(up = true))))
        assertTrue(craft.y < y, "takes off")
    }

    @Test
    fun pauseHoldsTheWorld() {
        begin()
        step(200)
        step(1, Input(pause = true))
        val before = game.picture.pixels.copyOf()
        step(50)
        assertTrue(game.isPaused && before.contentEquals(game.picture.pixels))
        step(1, Input(pause = true))
        assertFalse(game.isPaused)
        step(50)
        assertFalse(before.contentEquals(game.picture.pixels))
    }

    @Test
    fun emptyTankCostsALifeUntilNoneIsLeft() {
        for (lives in 3 downTo 1) {
            begin()
            val world = assertNotNull(game.world)
            assertEquals(lives, world.lives)
            world.multiplier = 4
            world.score = 234 // not enough for the high scores
            world.fuel = 0
            until(3000, Input(listOf(Keys(up = true)))) { game.world == null }
        }
        until(1000) { game.brightness == 256 } // bad luck
        step(1, Input(anyKey = true))
        until(100) { game.brightness == 0 }
        until(300) { game.brightness == 256 } // title scene
        step(1, Input(anyKey = true))
        until(100) { game.brightness == 0 }
        until(200) { game.brightness == 256 } // menu
        step(1, Input(function = 1))
        until(100) { game.brightness == 0 }
        until(100) { game.brightness == 256 } // story
        step(1, Input(anyKey = true))
        until(100) { game.brightness == 0 }
        step(130) // the music fades
        begin()
        val again = game.world!!
        assertEquals(listOf(0, 3, 1), listOf(again.score, again.lives, again.multiplier))
    }

    @Test
    fun clearedLevelLeadsToTheNextWithScoreAndLives() {
        begin()
        val first = game.world!!
        step(200)
        first.score = 777
        first.multiplier = 2
        first.isCleared = true
        first.endAttempt()
        until(300) { game.world == null }
        begin()
        val second = game.world!!
        assertEquals(Original.game.onePlayerLevels[1], second.level)
        assertEquals(listOf(777, 3, 2), listOf(second.score, second.lives, second.multiplier))
    }

    @Test
    fun escapeEndsTheGame() {
        begin()
        step(200)
        step(1, Input(quit = true))
        until(300) { game.world == null }
        step(300)
        assertEquals(256, game.brightness)
        assertNull(game.world)
    }

    @Test
    fun soundsFollowTheGame() {
        val heard = mutableListOf<SoundCue>()
        fun listen(input: Input = none) {
            game.step(input)
            heard += game.sounds
        }
        fun take() = heard.toList().also { heard.clear() }

        repeat(300) { listen() }
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.JINGLE_GET_READY)), take())
        listen(Input(anyKey = true))
        while (game.world == null) listen()
        listen()
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.MUSIC_GAME)), take())
        val world = game.world!!
        world.endAttempt()
        while (game.world != null) listen()
        take()
        repeat(125) { listen(); assertEquals(0, game.brightness) }
        assertEquals(listOf<SoundCue>(SoundCue.FadeOut), take())
        repeat(10) { listen() }
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.JINGLE_GET_READY)), take())
    }
}
