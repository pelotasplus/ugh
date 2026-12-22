package dev.pelotasplus.ugh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.rules.Game

/** Stands still while the window has no focus. */
@Composable
internal fun GameScreen(data: GameData, play: Play) {
    val game = play.game
    val speaker = play.speaker
    val stepper = play.stepper
    val keyboard = play.keyboard
    val focus = remember { FocusRequester() }
    val focused = LocalWindowInfo.current.isWindowFocused
    var frame by remember(game) { mutableLongStateOf(0L) }

    LaunchedEffect(game, focused) {
        keyboard.clear()
        speaker.isOn = focused
        if (!focused) return@LaunchedEffect
        focus.requestFocus()
        val clock = StepClock(Game.STEPS_PER_SECOND)
        while (true) withFrameNanos { now ->
            val steps = clock.advance(now)
            repeat(steps) {
                if (stepper.step(keyboard::take)) speaker.post(game.sounds)
            }
            stepper.onFrame(now)
            keyboard.isTyping = game.isTyping
            speaker.onFrame()
            if (steps > 0) frame++
        }
    }

    // The on-screen buttons come with the first touch and go with the first key.
    var usesTouch by remember { mutableStateOf(false) }
    var fingers by remember { mutableStateOf(emptyList<Offset>()) }
    val brightness = remember(frame) { game.brightness }
    val colors = remember(frame) { game.palette }
    val players = remember(frame) { if (play.friends == null) game.players else 1 }
    val trouble = remember(frame) { stepper.trouble }
    val rows = remember(frame) { game.rows }
    val isWaiting = remember(frame) { game.isWaiting && frame / BLINK_STEPS % 2 == 0L }
    val isPaused = remember(frame) { game.isPaused }
    val isPlaying = remember(frame) { game.world != null }
    val hasStone = remember(frame) {
        val crafts = game.world?.crafts.orEmpty()
        (game.pair?.let { crafts.drop(it.me).take(1) } ?: crafts).map { it.hasStone }
    }
    val isTyping = remember(frame) { game.isTyping }
    val hasSpace = remember(frame) { game.isTypingName }

    LaunchedEffect(isPaused, isPlaying) { if (!isPaused) play.asksToGiveUp = false }

    // Its buttons took the keyboard along.
    LaunchedEffect(isPaused, trouble != null) { focus.requestFocus() }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { e ->
                when (e.type) {
                    KeyEventType.KeyDown -> {
                        usesTouch = false
                        keyboard.onKey(e.key, down = true, e.utf16CodePoint)
                    }
                    KeyEventType.KeyUp -> keyboard.onKey(e.key, down = false)
                    else -> false
                }
            }
            .focusRequester(focus).focusable(),
    ) {
        val size = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val canvas by rememberUpdatedState(size)
        val shown = CanvasMapping.destRect(size.width, size.height, rows)
        val density = LocalDensity.current.density
        val pad = remember(size, density, players) { TouchPad(size, density, players) }
        val activePad by rememberUpdatedState(pad.takeIf { usesTouch && isPlaying && !isPaused && trouble == null })

        val isPausedNow by rememberUpdatedState(isPaused)

        Box(
            Modifier.fillMaxSize().pointerInput(keyboard) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (c in event.changes) if (c.changedToDown()) { // not on a button of Compose
                            if (c.type == PointerType.Touch) usesTouch = true
                            focus.requestFocus()
                            if (isPausedNow) {
                                keyboard.pause() // beside the menu: goes on
                            } else if (activePad?.buttonAt(c.position) == null) {
                                keyboard.onTap(CanvasMapping.toGame(c.position.x, c.position.y, canvas.width, canvas.height, game.rows))
                            }
                        }
                        fingers = event.changes.filter { it.type == PointerType.Touch && it.pressed && !it.isConsumed }.map { it.position }
                        keyboard.onTouch(activePad?.keys(fingers).orEmpty())
                    }
                }
            },
        ) {
            val palette = remember(colors, brightness) { colors.dimmed(brightness) }
            GameCanvas(game.picture, palette, Modifier.fillMaxSize(), frame, rows)
            if (isWaiting) {
                val pixel = (shown.width / 320 / density).dp
                StartHint(data, pixel, Modifier.align(Alignment.TopCenter).padding(top = (shown.top / density).dp + pixel * 8))
            }
            activePad?.let {
                TouchPadView(it, data, fingers, hasStone, Modifier.fillMaxSize())
                PauseButton(data, keyboard::pause, Modifier.align(Alignment.TopEnd))
            }
            if (isTyping && usesTouch) {
                // Below the picture if it fits there, else over its top: what is typed is near the bottom.
                val below = (shown.bottom / density).dp
                val top = if ((size.height / density).dp - below >= LETTER_PAD_HEIGHT) below else 0.dp
                LetterPad(data, hasSpace, keyboard::type, Modifier.align(Alignment.TopCenter).padding(top = top))
            }
            if (trouble != null) {
                fun giveUp() {
                    stepper.part()
                    keyboard.clear()
                }
                WaitingMenu(data, trouble, ::giveUp, Modifier.align(Alignment.Center))
            } else if (isPaused) PauseMenu(data, play.isMuted, play.asksToGiveUp, keyboard::pause, play::mute, keyboard::quit, Modifier.align(Alignment.Center))
        }
    }
}

private const val BLINK_STEPS = 40
