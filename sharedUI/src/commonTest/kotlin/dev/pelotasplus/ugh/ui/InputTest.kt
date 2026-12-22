package dev.pelotasplus.ugh.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import dev.pelotasplus.ugh.rules.Keys
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InputTest {
    @Test
    fun clockKeepsSeventyStepsAtAnyRate() {
        for (hz in listOf(30, 60, 70, 90, 120, 144)) {
            val clock = StepClock(70)
            val steps = (0L..10L * hz).sumOf { clock.advance(it * 1_000_000_000 / hz) }
            assertTrue(steps in 699..700, "$hz Hz: $steps")
        }
    }

    @Test
    fun clockDropsAStall() {
        val clock = StepClock(70)
        assertEquals(0, clock.advance(5))
        assertEquals(8, clock.advance(60_000_000_000))
        assertTrue(clock.advance(60_014_300_000) <= 2)
        assertEquals(0, clock.advance(1)) // time never runs backwards
    }

    @Test
    fun muteTogglesOncePerPressAndIsNoAnyKey() {
        var toggles = 0
        val keyboard = Keyboard(onMute = { toggles++ })
        repeat(3) { keyboard.onKey(Key.M, down = true) }
        assertEquals(1, toggles)
        assertFalse(keyboard.take().anyKey)
        keyboard.onKey(Key.M, down = false)
        keyboard.onKey(Key.M, down = true)
        assertEquals(2, toggles)
    }

    @Test
    fun shortTapCountsOnceAndRepeatsDoNot() {
        val keyboard = Keyboard()
        assertTrue(keyboard.onKey(Key.DirectionUp, down = true))
        keyboard.onKey(Key.DirectionUp, down = false)
        keyboard.take().let { assertEquals(Keys(up = true), it.keys[0]); assertTrue(it.anyKey) }
        assertEquals(Keys.NONE, keyboard.take().keys[0])

        keyboard.onKey(Key.P, down = true)
        keyboard.take().let { assertTrue(it.pause); assertFalse(it.anyKey) }
        keyboard.onKey(Key.P, down = true) // the system's key repeat
        assertFalse(keyboard.take().pause)
    }

    @Test
    fun heldKeysStayUntilReleasedOrCleared() {
        val keyboard = Keyboard()
        keyboard.onKey(Key.DirectionLeft, down = true)
        keyboard.onKey(Key.Spacebar, down = true)
        repeat(3) { assertEquals(Keys(left = true, fire = true), keyboard.take().keys[0]) }
        keyboard.onKey(Key.Spacebar, down = false)
        assertEquals(Keys(left = true), keyboard.take().keys[0])
        keyboard.clear()
        assertEquals(Keys.NONE, keyboard.take().keys[0])
        assertFalse(keyboard.onKey(Key.F6, down = true))
    }

    @Test
    fun lettersAreNoCommandsWhileTyping() {
        var toggles = 0
        val keyboard = Keyboard(onMute = { toggles++ })
        keyboard.isTyping = true
        keyboard.onKey(Key.M, down = true, 'm'.code)
        keyboard.onKey(Key.P, down = true, 'p'.code)
        keyboard.onKey(Key.Backspace, down = true, 8)
        keyboard.onKey(Key.Enter, down = true, 10)
        val input = keyboard.take()
        assertEquals(listOf('m', 'p', '\b', '\n'), input.typed)
        assertEquals(0, toggles)
        assertFalse(input.pause)
        assertTrue(keyboard.take().typed.isEmpty())
    }

    @Test
    fun teamModeSplitsTheKeyboard() {
        val keyboard = Keyboard()
        listOf(Key.DirectionUp, Key.CtrlRight, Key.A, Key.CtrlLeft).forEach { keyboard.onKey(it, down = true) }
        assertEquals(listOf(Keys(up = true, fire = true), Keys(left = true, fire = true)), keyboard.take(2).keys)
        assertEquals(listOf(Keys(up = true, fire = true)), keyboard.take(1).keys)
        keyboard.onKey(Key.F3, down = true)
        assertEquals(3, keyboard.take().function)
        assertEquals(null, keyboard.take().function)
    }

    @Test
    fun arrowsAndEnterAgainstWasdAndSpace() {
        fun pressed(keys: List<Key>) = Keyboard().apply { keys.forEach { onKey(it, down = true) } }.take(2).keys
        val all = Keys(up = true, down = true, left = true, right = true, fire = true)
        val arrows = listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)
        assertEquals(listOf(all, Keys.NONE), pressed(arrows + Key.Enter))
        assertEquals(listOf(Keys.NONE, all), pressed(listOf(Key.W, Key.A, Key.S, Key.D, Key.Spacebar)))
        assertEquals(listOf(Keys.NONE, Keys(down = true)), pressed(listOf(Key.S)))
        assertEquals(listOf(Keys.NONE, Keys(right = true)), pressed(listOf(Key.D)))
    }

    @Test
    fun touchAddsToTheKeysAndShortTouchesCount() {
        val keyboard = Keyboard()
        keyboard.onKey(Key.DirectionLeft, down = true)
        keyboard.onTouch(listOf(Keys(up = true)))
        keyboard.onTouch(emptyList())
        assertEquals(Keys(up = true, left = true), keyboard.take().keys[0])
        assertEquals(Keys(left = true), keyboard.take().keys[0])
        keyboard.onTap(10 to 20)
        keyboard.take().let { assertEquals(10 to 20, it.tap); assertTrue(it.anyKey) }
        assertEquals(null, keyboard.take().tap)
    }

    @Test
    fun touchButtonsFitAndDoNotOverlapOnAnyScreen() {
        val screens = listOf(Size(900f, 400f), Size(640f, 360f), Size(1280f, 800f), Size(400f, 860f), Size(800f, 1280f))
        for (screen in screens) for (players in 1..2) {
            val pad = TouchPad(screen, 1f, players)
            assertEquals(5 * players, pad.buttons.size)
            for (b in pad.buttons) {
                val name = "$screen, $players players, ${b.player} ${b.key}"
                assertTrue(b.center.x - b.radius >= 0 && b.center.x + b.radius <= screen.width, name)
                assertTrue(b.center.y - b.radius >= 0 && b.center.y + b.radius <= screen.height, name)
                assertEquals(b, pad.buttonAt(b.center), name)
                for (o in pad.buttons) if (o != b) assertTrue((o.center - b.center).getDistance() > o.radius + b.radius, "$name on ${o.key}")
            }
            assertEquals(null, pad.buttonAt(Offset(screen.width / 2, 0f)))
        }
    }

    @Test
    fun twoThumbsAndTwoPlayers() {
        val pad = TouchPad(Size(1280f, 800f), 1f, players = 2)
        fun at(player: Int, key: TouchKey) = pad.buttons.first { it.player == player && it.key == key }.center
        assertTrue(at(1, TouchKey.UP).x < at(0, TouchKey.LEFT).x, "player 2 is on the left")
        val keys = pad.keys(listOf(at(0, TouchKey.LEFT), at(0, TouchKey.UP), at(1, TouchKey.FIRE)))
        assertEquals(listOf(Keys(left = true, up = true), Keys(fire = true)), keys)
    }

    @Test
    fun fewerRowsFillTheHeightAndStayCentred() {
        val wide = CanvasMapping.destRect(2772f, 1240f, rows = 192)
        assertEquals(listOf(0f, 1240f), listOf(wide.top, wide.bottom))
        assertTrue(abs(wide.left - (2772 - wide.right)) <= 1)
        assertEquals(96, CanvasMapping.toGame(1386f, 620f, 2772f, 1240f, rows = 192)?.second)
        val upright = CanvasMapping.destRect(400f, 800f, rows = 192)
        assertEquals(listOf(0f, 256f, 400f, 544f), listOf(upright.left, upright.top, upright.right, upright.bottom))
    }
}
