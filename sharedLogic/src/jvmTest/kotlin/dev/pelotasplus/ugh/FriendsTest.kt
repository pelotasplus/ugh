package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Together
import dev.pelotasplus.ugh.rules.Wish
import dev.pelotasplus.ugh.rules.rockLines
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FriendsTest {
    private class Fake : Friends {
        override var state: Friends.State = Friends.Looks()
        override var onMessage: (ByteArray) -> Unit = {}
        val calls = mutableListOf<String>()
        override fun search(wish: Wish) {
            calls += "search ${wish.level} ${wish.difficulty}"
            state = Friends.Looks()
        }
        override fun answer(yes: Boolean) { calls += "answer $yes" }
        override fun stop() { calls += "stop" }
        override fun send(message: ByteArray) = Unit
    }

    private val data = Original.game
    private val friends = Fake()
    private val storage = MapStorage("settings" to "MEDIUM 2 5 7")
    private val game = Game(data, storage = storage, friends = friends)

    private fun step(frames: Int, input: Input = Input()) = repeat(frames) { game.step(input) }

    private fun picture() = game.picture.pixels.copyOf()

    @Test
    fun searchesFromTheMenuAndGoesBack() {
        step(120)
        val menu = picture()
        step(1, Input(function = 5))
        step(100)
        assertTrue(game.isSearching)
        assertEquals(listOf("search 7 MEDIUM"), friends.calls)
        step(5000) // does not wander off
        assertTrue(game.isSearching)
        step(1, Input(tap = 160 to 165))
        step(300)
        assertContentEquals(menu, picture())
        assertEquals("stop", friends.calls.last())
    }

    @Test
    fun asksAndPlaysAndGivingUpLeadsToTheMenu() {
        step(120)
        val menu = picture()
        step(1, Input(function = 1))
        step(100)
        val looks = picture()
        step(1, Input(function = 1)) // nobody to say yes to
        friends.state = Friends.Asks("Sam's Phone_7 {with a really long name}")
        step(1)
        assertTrue(!looks.contentEquals(picture()))
        step(1, Input(tap = 160 to 140))
        assertEquals(listOf("search 0 MEDIUM", "answer true"), friends.calls)
        friends.state = Friends.Plays("SAM", 1, Together(2, Difficulty.EASY, 9), 4)
        step(300)
        assertNotNull(game.pair)
        step(1, Input(anyKey = true))
        step(100)
        val world = assertNotNull(game.world)
        assertEquals(data.teamLevels[2], world.level)
        step(1, Input(quit = true))
        step(400)
        step(1, Input(anyKey = true)) // bad luck
        step(400)
        assertNull(game.pair)
        assertContentEquals(menu, picture())
    }

    @Test
    fun goesOnAloneWhenTheOtherIsGone() {
        game.join(Friends.Plays("SAM", 0, Together(0, Difficulty.EASY, 9), 4))
        step(300)
        game.part()
        assertNull(game.pair)
        step(1000)
        assertNull(game.world)
        assertEquals(256, game.brightness)
    }

    @Test
    fun givesUpAtGetReadyAndPausesThere() {
        game.join(Friends.Plays("SAM", 0, Together(0, Difficulty.EASY, 9), 4))
        step(300)
        step(1, Input(pause = true))
        assertTrue(game.isPaused)
        step(1, Input(anyKey = true))
        assertNotNull(game.pair)
        step(1, Input(quit = true))
        assertTrue(!game.isPaused && game.pair == null)
        step(400)
        assertNull(game.world)
    }

    @Test
    fun getReadyHasRoomForTheDifficulty() {
        for (l in data.teamLevels) for (t in data.texts.getReady(1, l).lines) assertTrue(t.y !in 113..143, "$t")
    }

    @Test
    fun namesFitTheGamesLetters() {
        assertEquals(listOf("LOOKING FOR A", "FRIEND..."), rockLines("Looking for a friend...", 19))
        assertEquals(listOf("SAM'S ONEPLUS 7T", "A B"), rockLines("Sam's OnePlus 7T\n\na_b {}"))
        assertEquals(listOf("X".repeat(20), "X"), rockLines("x".repeat(21)))
    }
}
