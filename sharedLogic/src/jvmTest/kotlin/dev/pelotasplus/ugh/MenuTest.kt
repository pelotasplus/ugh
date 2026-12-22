package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.data.TextLine
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.drawTextScreen
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuTest {
    private val data = Original.game
    private val game = Game(data)

    private val heard = mutableListOf<SoundCue>()

    private fun step(frames: Int, input: Input = Input()) = repeat(frames) {
        game.step(input)
        heard += game.sounds
    }

    private fun ready() = step(120).also { assertEquals(256, game.brightness) }

    private fun type(text: String) = text.forEach { step(1, Input(anyKey = true, typed = listOf(it))) }

    /** From the menu into the level. */
    private fun start(input: Input = Input(function = 1)) {
        step(1, input)
        step(100)
        step(1, Input(anyKey = true)) // story
        step(300)
        step(1, Input(anyKey = true))
        step(70)
        assertNotNull(game.world, "started")
    }

    private fun shows(difficulty: Int, players: Int, password: String) {
        val screen = data.texts.menu(difficulty, players - 1)
        val lines = screen.lines.filter { it.y != 136 && it.y != 176 } + TextLine(password, 0, 176)
        val expected = Framebuffer().apply { drawTextScreen(data, TextScreen(screen.waterRow, screen.hasTitle, lines)) }
        assertContentEquals(expected.pixels, game.picture.pixels)
    }

    @Test
    fun startsDarkWithTheTitleMusic() {
        game.step(Input())
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.MUSIC_TITLE)), game.sounds)
        step(39)
        assertEquals(0, game.brightness)
        ready()
        shows(1, 1, "NONE")
        step(5000, Input(anyKey = true)) // no other key does anything
        shows(1, 1, "NONE")
    }

    @Test
    fun choosesByKeyDigitAndTap() {
        ready()
        step(1, Input(function = 3))
        shows(2, 1, "NONE")
        type("3")
        shows(0, 1, "NONE")
        step(1, Input(tap = 60 to 110))
        shows(1, 1, "NONE")
        step(1, Input(tap = 60 to 125))
        shows(1, 2, "NONE")
        step(1, Input(tap = 60 to 145)) // the missing line F5
        shows(1, 2, "NONE")
    }

    @Test
    fun startsLevelOneWithoutPassword() {
        ready()
        start()
        assertEquals(data.onePlayerLevels[0], game.world!!.level)
        assertEquals(listOf(1, 3), listOf(game.world!!.players, game.world!!.lives))
    }

    @Test
    fun passwordLeadsToItsLevelInTheChosenMode() {
        ready()
        step(1, Input(function = 4))
        step(1, Input(function = 2))
        assertTrue(game.isTyping)
        step(1)
        shows(1, 2, "?")
        val level = data.teamLevels[5]
        type(level.password.lowercase() + "x- \b")
        step(16)
        shows(1, 2, level.password)
        type("\n")
        assertFalse(game.isTyping)
        assertNull(game.world)
        start(Input(typed = listOf(Input.ENTER)))
        assertEquals(level, game.world!!.level)
        assertEquals(2, game.world!!.crafts.size)
    }

    @Test
    fun unknownPasswordIsLevelOneAndTwentyLettersAreTheMost() {
        ready()
        step(1, Input(tap = 5 to 180))
        type("A".repeat(25) + "\n")
        shows(1, 1, "A".repeat(20))
        start()
        assertEquals(data.onePlayerLevels[0], game.world!!.level)
    }

    @Test
    fun givingUpWhilePausedLeadsBackToTheMenuWithItsSettings() {
        ready()
        step(1, Input(function = 3))
        start()
        step(10)
        step(1, Input(pause = true))
        assertTrue(game.isPaused)
        step(1, Input(quit = true))
        assertFalse(game.isPaused)
        step(400)
        step(1, Input(anyKey = true)) // bad luck
        step(250)
        step(1, Input(anyKey = true)) // title scene
        step(200)
        shows(2, 1, "NONE")
    }

    @Test
    fun lastLevelEndsTheGame() {
        ready()
        step(1, Input(function = 2))
        type(data.onePlayerLevels.last().password + "\n")
        start()
        game.world!!.isCleared = true
        game.world!!.endAttempt()
        step(400)
        assertTrue(SoundCue.Start(SoundId.MUSIC_ENDING) in heard)
        step(1, Input(anyKey = true))
        step(250)
        step(1, Input(anyKey = true)) // title scene
        step(200)
        shows(1, 1, data.onePlayerLevels.last().password)
    }
}
