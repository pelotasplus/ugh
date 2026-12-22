package dev.pelotasplus.ugh.ui

import androidx.compose.ui.input.key.Key
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Keys

/** Collects keys and touches between two steps. A tap shorter than a step still counts for one. */
class Keyboard(private val onMute: () -> Unit = {}) {
    private val held = mutableSetOf<Key>()
    private val pressed = mutableSetOf<Key>()
    private val typed = mutableListOf<Char>()
    private var tap: Pair<Int, Int>? = null
    private var tapped = false
    private var touched = List(PLAYERS) { Keys.NONE }
    private val touchedSince = MutableList(PLAYERS) { Keys.NONE }
    private var paused = false
    private var quit = false

    /** Letters are for a password, not for commands. */
    var isTyping = false

    /** [codePoint] is the character, 0 if none. Returns whether the game uses [key]. */
    fun onKey(key: Key, down: Boolean, codePoint: Int = 0): Boolean {
        if (!down) {
            held -= key
        } else if (held.add(key)) { // not the system's key repeat
            pressed += key
            if (!isTyping) when (key) {
                Key.M -> onMute()
                Key.P -> paused = true
                Key.Escape -> quit = true
            }
            when (key) {
                Key.Enter, Key.NumPadEnter -> typed += Input.ENTER
                Key.Backspace -> typed += Input.BACKSPACE
                else -> if (codePoint in 0x20..0x7E) typed += codePoint.toChar()
            }
        }
        return key in USED
    }

    /** A click or touch at [at] in the picture, or null beside it: goes on where any key would. */
    fun onTap(at: Pair<Int, Int>?) {
        tapped = true
        tap = at
    }

    /** What the on-screen buttons hold, by player; empty for nothing. */
    fun onTouch(keys: List<Keys>) {
        touched = List(PLAYERS) { keys.getOrElse(it) { Keys.NONE } }
        touched.forEachIndexed { i, k -> touchedSince[i] = touchedSince[i] + k }
    }

    fun type(c: Char) {
        typed += c
    }

    fun pause() {
        paused = true
    }

    fun quit() {
        quit = true
    }

    /** What happened since the last call. */
    fun take(players: Int = 1): Input {
        fun on(keys: Set<Key>) = keys.any { it in held || it in pressed }
        val input = Input(
            keys = (if (players == 2) TEAM else ALONE).mapIndexed { i, k ->
                Keys(on(k.up), on(k.down), on(k.left), on(k.right), on(k.fire)) + touched[i] + touchedSince[i]
            },
            anyKey = tapped || pressed.any { it != Key.P && it != Key.M },
            quit = quit,
            pause = paused,
            function = FUNCTIONS.indexOfFirst { it in pressed }.takeIf { it >= 0 }?.plus(1),
            typed = typed.toList(),
            tap = tap,
        )
        forget()
        return input
    }

    /** When the window loses the keyboard, releases get lost too. */
    fun clear() {
        held.clear()
        touched = List(PLAYERS) { Keys.NONE }
        forget()
    }

    private fun forget() {
        pressed.clear()
        typed.clear()
        tap = null
        tapped = false
        touchedSince.fill(Keys.NONE)
        paused = false
        quit = false
    }

    private class Layout(val up: Set<Key>, val down: Set<Key>, val left: Set<Key>, val right: Set<Key>, val fire: Set<Key>)

    private companion object {
        const val PLAYERS = 2
        val FUNCTIONS = listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5)

        val ALONE = listOf(
            Layout(
                setOf(Key.DirectionUp, Key.NumPad8),
                setOf(Key.DirectionDown, Key.NumPad2),
                setOf(Key.DirectionLeft, Key.NumPad4),
                setOf(Key.DirectionRight, Key.NumPad6),
                setOf(Key.Spacebar, Key.CtrlRight, Key.CtrlLeft, Key.NumPad0),
            ),
        )

        // The original has W Z A S for player 2 and only Ctrl or the keypad for stones. Laptops have no right Ctrl, and
        // browsers close the tab on Ctrl W.
        val TEAM = listOf(
            Layout(
                setOf(Key.DirectionUp),
                setOf(Key.DirectionDown),
                setOf(Key.DirectionLeft),
                setOf(Key.DirectionRight),
                setOf(Key.Enter, Key.CtrlRight, Key.NumPad0),
            ),
            Layout(
                setOf(Key.W, Key.NumPad8),
                setOf(Key.S, Key.NumPad2),
                setOf(Key.A, Key.NumPad4),
                setOf(Key.D, Key.NumPad6),
                setOf(Key.Spacebar, Key.CtrlLeft, Key.NumPadEnter),
            ),
        )

        val USED = (ALONE + TEAM).flatMap { it.up + it.down + it.left + it.right + it.fire }.toSet() +
            FUNCTIONS + setOf(Key.Escape, Key.P, Key.M, Key.Backspace)

        operator fun Keys.plus(k: Keys) = Keys(up || k.up, down || k.down, left || k.left, right || k.right, fire || k.fire)
    }
}
