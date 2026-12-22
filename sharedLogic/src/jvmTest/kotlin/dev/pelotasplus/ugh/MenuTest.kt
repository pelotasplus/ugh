package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.data.TextLine
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.drawTextScreen
import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Difficulty.EASY
import dev.pelotasplus.ugh.rules.Difficulty.HARD
import dev.pelotasplus.ugh.rules.Difficulty.MEDIUM
import dev.pelotasplus.ugh.rules.Difficulty.SUPER_EASY
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Settings
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuTest {
    private val data = Original.game
    private val storage = MapStorage()
    private var game = Game(data, storage = storage)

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

    private fun shows(difficulty: Difficulty, players: Int, password: String, resume: Int? = null) {
        val screen = data.texts.menu(maxOf(difficulty.ordinal - 1, 0), players - 1)
        val lines = screen.lines.filter { it.y != 136 && it.y != 176 && (it.y != 104 || difficulty != SUPER_EASY) } + listOfNotNull(
            TextLine(password, 0, 176),
            TextLine(" F3: SUPER EASY", 0, 104).takeIf { difficulty == SUPER_EASY },
            resume?.let { TextLine(" F5: RESUME LEVEL $it", 0, 136) },
        )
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
        shows(EASY, 1, "NONE")
        step(5000, Input(anyKey = true)) // no other key does anything
        shows(EASY, 1, "NONE")
    }

    @Test
    fun choosesByKeyDigitAndTap() {
        ready()
        step(1, Input(function = 3))
        shows(MEDIUM, 1, "NONE")
        type("3")
        shows(HARD, 1, "NONE")
        step(1, Input(tap = 60 to 110))
        shows(SUPER_EASY, 1, "NONE")
        step(1, Input(tap = 60 to 110))
        shows(EASY, 1, "NONE")
        step(1, Input(tap = 60 to 125))
        shows(EASY, 2, "NONE")
        step(1, Input(tap = 60 to 145)) // nothing to resume
        step(1, Input(function = 5))
        step(100)
        shows(EASY, 2, "NONE")
    }

    @Test
    fun remembersSettingsAndTheFurthestLevelOfEachMode() {
        ready()
        step(1, Input(function = 3))
        start()
        game.world!!.isCleared = true
        game.world!!.endAttempt()
        step(400)

        game = Game(data, storage = storage)
        ready()
        shows(MEDIUM, 1, "NONE", resume = 2)
        step(1, Input(function = 4))
        shows(MEDIUM, 2, "NONE")
        step(1, Input(function = 4))
        start() // from level 1 again
        assertEquals("MEDIUM 1 1 0", storage.texts["settings"])

        game = Game(data, storage = storage)
        ready()
        step(1, Input(tap = 60 to 145))
        step(64 + 126 + 70)
        step(1, Input(anyKey = true)) // get ready, no story
        step(70)
        assertEquals(data.onePlayerLevels[1], game.world!!.level)
        assertEquals(listOf(0, 3), listOf(game.world!!.score, game.world!!.lives))
    }

    @Test
    fun damagedSettingsAreForgottenAndLevelsStayInRange() {
        for (bad in listOf("", "EASY", "EASY 3 0 0", "NONE 1 0 0", "EASY 1 -1 0", "EASY 1 0 0 0")) assertNull(Settings.parse(bad), bad)
        assertEquals(Settings(HARD, 2, listOf(3, 4)), Settings.parse(Settings(HARD, 2, listOf(3, 4)).toText()))
        game = Game(data, storage = MapStorage("settings" to "HARD 1 999 0"))
        ready()
        shows(HARD, 1, "NONE", resume = data.onePlayerLevels.size)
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
        shows(EASY, 2, "?")
        val level = data.teamLevels[5]
        type(level.password.lowercase() + "x- \b")
        step(16)
        shows(EASY, 2, level.password)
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
        shows(EASY, 1, "A".repeat(20))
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
        shows(MEDIUM, 1, "NONE")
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
        shows(EASY, 1, data.onePlayerLevels.last().password, resume = data.onePlayerLevels.size)
    }

    @Test
    fun onlyLevelsUseTheLastRows() {
        repeat(30_000) { // logo, credits, high scores and the menu again
            game.step(Input(typed = if (it == 200) listOf('c') else emptyList()))
            assertEquals(192, game.rows)
            assertTrue((192 * 320 until 200 * 320).all { p -> game.picture.pixels[p].toInt() == 0 }, "frame $it")
        }
        game = Game(data, firstLevel = 0)
        step(200)
        assertEquals(192, game.rows)
        step(1, Input(anyKey = true))
        step(100)
        assertEquals(200, game.rows)
    }
}
