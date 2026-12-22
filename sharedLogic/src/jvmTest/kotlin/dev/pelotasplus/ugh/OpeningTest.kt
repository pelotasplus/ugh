package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Opening
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OpeningTest {
    private val data = Original.game
    private val key = Input(anyKey = true)

    private fun Game.steps(frames: Int, input: Input = Input()) = repeat(frames) { step(input) }

    private fun Game.shows(number: Int) {
        assertContentEquals(data.pictures[number].pixels, picture.pixels, "picture $number")
        assertSame(data.pictures[number].palette, palette)
        assertEquals(256, brightness)
    }

    /** The next step starts the music and the scene with the logo. */
    private fun Game.isAtTitleScene() {
        assertSame(data.palette, palette)
        step(Input())
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.MUSIC_TITLE)), sounds)
    }

    @Test
    fun showsFourSilentPicturesAsLongAsTheOriginal() {
        val game = Game(data, opening = Opening.PLAYS)
        for ((i, hold) in listOf(280, 280, 140, 420).withIndex()) {
            game.steps(64)
            game.shows(i)
            repeat(hold) {
                game.step(Input())
                assertEquals(256, game.brightness)
                assertTrue(game.sounds.isEmpty())
            }
            assertFalse(game.isWaiting)
            game.steps(64)
            assertEquals(0, game.brightness)
        }
        game.isAtTitleScene()
    }

    @Test
    fun aKeyGoesToTheNextPictureAndGivingUpSkipsThem() {
        val game = Game(data, opening = Opening.PLAYS)
        game.steps(64)
        game.step(key)
        game.steps(63 + 64)
        game.shows(1)
        game.step(Input(anyKey = true, quit = true))
        game.steps(63)
        game.isAtTitleScene()
    }

    @Test
    fun theTitleWaitsForThePlayer() {
        val game = Game(data, opening = Opening.WAITS)
        game.steps(280 + 280 + 140 + 3 * 128 + 64)
        game.shows(3)
        assertTrue(game.isWaiting)
        game.steps(5000)
        game.shows(3)
        game.step(key)
        assertFalse(game.isWaiting)
        game.steps(63)
        game.isAtTitleScene()
    }

    @Test
    fun givingUpLeadsToTheWaitingTitleButNotPastIt() {
        val game = Game(data, opening = Opening.WAITS)
        val escape = Input(anyKey = true, quit = true)
        game.step(escape)
        game.steps(64)
        game.shows(3)
        game.step(escape)
        game.steps(100)
        assertTrue(game.isWaiting)
        game.step(key)
        game.steps(63)
        game.isAtTitleScene()
    }

    @Test
    fun theTitleDoesNotWaitForAPlayerWhoWasHereBefore() {
        val game = Game(data, opening = Opening.WAITS)
        game.steps(64)
        game.step(key)
        game.steps(63 + 280 + 140 + 2 * 128 + 64)
        game.shows(3)
        assertFalse(game.isWaiting)
        game.steps(420 + 64)
        game.isAtTitleScene()
    }

    @Test
    fun aKeyLeadsFromTheLogoSceneToTheMenuWithTheMusicGoingOn() {
        val game = Game(data, opening = Opening.PLAYS)
        game.step(Input(quit = true))
        game.isAtTitleScene()
        game.steps(100)
        game.step(key)
        repeat(64 + 41 + 64) {
            game.step(Input())
            assertTrue(game.sounds.isEmpty())
        }
        assertEquals(256, game.brightness)
        game.step(Input(function = 1))
        assertEquals(252, game.brightness, "the menu listens")
    }

    @Test
    fun goesRoundWhileNobodyPlays() {
        val game = Game(data, opening = Opening.PLAYS)
        game.step(Input(quit = true))
        val sounds = mutableListOf<SoundCue>()
        /** Frames from dark to dark. */
        fun visible(): Int {
            var frames = 0
            while (game.brightness == 0 || frames == 0) { game.step(Input()); sounds += game.sounds; if (game.brightness > 0) frames++ }
            while (game.brightness > 0) { game.step(Input()); sounds += game.sounds; if (game.brightness > 0) frames++ }
            return frames
        }
        repeat(2) {
            val lengths = List(12) { visible() }
            // Without the 127 frames of fading: as long as in the original.
            assertEquals(List(8) { 350 }, lengths.subList(1, 9).map { it - 127 }, "credits")
            assertEquals(listOf(1400, 2100), listOf(lengths[10], lengths[11]).map { it - 127 }, "high scores, menu")
            assertEquals(3129 - 621, lengths[9] - lengths[0], "parade and logo")
        }
        assertEquals(listOf<SoundCue>(SoundCue.Start(SoundId.MUSIC_TITLE)), sounds)
    }

    @Test
    fun anyKeyLeadsToTheMenu() {
        for (frames in listOf(300, 621 + 64 + 200, 621 + 64 + 10, 621 + 8 * 520 + 700, 621 + 8 * 520 + 3129 + 600)) {
            val game = Game(data, opening = Opening.PLAYS)
            game.step(Input(quit = true))
            game.steps(64 + frames)
            game.step(key)
            game.steps(64 + 41 + 65)
            game.step(Input(function = 2))
            assertTrue(game.isTyping, "after $frames frames")
        }
    }
}
