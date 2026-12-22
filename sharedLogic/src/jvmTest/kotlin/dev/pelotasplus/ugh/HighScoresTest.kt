package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.audio.SoundCue
import dev.pelotasplus.ugh.data.HighScore
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.data.TextLine
import dev.pelotasplus.ugh.data.TextScreen
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.drawTextScreen
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.HighScores
import dev.pelotasplus.ugh.rules.Input
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HighScoresTest {
    private val data = Original.game
    private val shipped = HighScores(data.highScores)
    private val storage = MapStorage()
    private val saved get() = storage.texts["highscores"]
    private val heard = mutableListOf<SoundCue>()
    private val game = Game(data, firstLevel = 0, storage = storage)
    private val key = Input(anyKey = true)

    private fun step(frames: Int, input: Input = Input()) = repeat(frames) {
        game.step(input)
        heard += game.sounds
    }

    private fun type(text: String) = text.forEach { step(1, Input(anyKey = true, typed = listOf(it))) }

    /** Plays one life and loses it with [score], up to the end of "bad luck". */
    private fun lose(score: Int) {
        step(100)
        step(1, key)
        step(70)
        val world = game.world!!
        world.score = score
        world.quit()
        while (game.world != null) step(1)
        step(200)
        step(1, key)
        heard.clear()
        step(64 + 126 + 40 + 70)
    }

    private fun shows(screen: TextScreen) =
        assertContentEquals(Framebuffer().apply { drawTextScreen(data, screen) }.pixels, game.picture.pixels)

    @Test
    fun shippedTableLooksLikeTheOriginals() =
        assertEquals(data.texts.defaultScores(), data.texts.highScores(data.highScores))

    @Test
    fun equalScoreGoesAboveAndTheLastDropsOut() {
        val third = shipped.entries[2]
        val after = shipped.with("ME", third.score)
        assertEquals(shipped.entries.take(2) + HighScore("ME", third.score) + shipped.entries.subList(2, 4), after.entries)
        assertNull(shipped.rank(shipped.entries.last().score - 1))
        assertEquals("INCOGNITUS", shipped.with("", 999_999).entries[0].name)
    }

    @Test
    fun survivesSavingButNotDamage() {
        val table = shipped.with("A B  ", 123_456).with("   ", 200_000)
        assertEquals(table.entries, HighScores.parse(table.toText(), 5)?.entries)
        for (bad in listOf("", "x", table.toText() + "\n1 X", table.toText().drop(3), "1 A\n2 B\n3 C\n4 D\n5 E")) {
            assertNull(HighScores.parse(bad, 5), bad)
        }
    }

    @Test
    fun aGoodScoreAsksForTheNameThenShowsTheTable() {
        lose(500_000)
        assertTrue(game.isTyping && game.isTypingName)
        assertEquals(listOf(SoundCue.FadeOut, SoundCue.Start(SoundId.MUSIC_ENDING)), heard)
        type("ol\bk 9-!")
        step(16)
        val entry = data.texts.nameEntry()
        shows(entry.copy(lines = entry.lines + TextLine("OK 9", 0, 160)))
        type("ABCDEFGHIJKL")
        shows(entry.copy(lines = entry.lines + TextLine("OK 9ABCDEFGH", 0, 160)))
        step(1, Input(anyKey = true, quit = true))
        assertTrue(game.isTyping, "no way out but Enter")
        assertNull(saved)
        type("\n")
        assertFalse(game.isTyping)
        val expected = listOf(HighScore("OK 9ABCDEFGH", 500_000)) + shipped.entries.take(4)
        assertEquals(expected, HighScores.parse(saved!!, 5)?.entries)
        step(64 + 40 + 70)
        shows(data.texts.highScores(expected))
        heard.clear()
        step(1, key)
        step(64 + 126 + 10)
        assertEquals(listOf(SoundCue.FadeOut, SoundCue.Start(SoundId.MUSIC_TITLE)), heard)
    }

    @Test
    fun aPoorScoreLeadsToTheLogo() {
        lose(shipped.entries.last().score - 1)
        assertFalse(game.isTyping)
        assertEquals(listOf(SoundCue.FadeOut, SoundCue.Start(SoundId.MUSIC_TITLE)), heard)
        assertNull(saved)
    }
}
