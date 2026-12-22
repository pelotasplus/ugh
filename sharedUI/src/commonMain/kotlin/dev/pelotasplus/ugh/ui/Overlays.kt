package dev.pelotasplus.ugh.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.render.Sprite
import dev.pelotasplus.ugh.render.rockBackspace
import dev.pelotasplus.ugh.render.rockPause
import dev.pelotasplus.ugh.render.rockSlab
import dev.pelotasplus.ugh.render.rockSpace
import dev.pelotasplus.ugh.render.rockText
import dev.pelotasplus.ugh.render.wetSlab
import dev.pelotasplus.ugh.render.toArgb
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.rockLines
import kotlin.math.roundToInt

// Sizes in pixels of the art.
private const val PANEL_WIDTH = 204
private const val PANEL_HEIGHT = 112
private const val WIDE_PANEL_WIDTH = 284
private const val WAITING_LETTERS = 16
private const val SLAB_WIDTH = 176
private const val SLAB_HEIGHT = 26

@Composable
internal fun PauseMenu(
    data: GameData, isMuted: Boolean, asksToGiveUp: Boolean, onContinue: () -> Unit, onMute: () -> Unit, onQuit: () -> Unit, modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val pixel = minOf(2.2.dp, maxWidth / PANEL_WIDTH, maxHeight / PANEL_HEIGHT)
        // A tap beside the menu goes on, but not one that just misses a slab.
        Box(Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }, Alignment.Center) {
            Picture(data, remember(data) { wetSlab(data, PANEL_WIDTH, PANEL_HEIGHT) }, pixel)
            var isGivingUp by remember(asksToGiveUp) { mutableStateOf(asksToGiveUp) }
            Column(verticalArrangement = Arrangement.spacedBy(pixel * 6), horizontalAlignment = Alignment.CenterHorizontally) {
                @Composable
                fun Slab(label: String, onClick: () -> Unit) =
                    RockButton(data, remember(data, label) { rockSlab(data, SLAB_WIDTH, SLAB_HEIGHT, label) }, pixel, label, onClick)
                if (isGivingUp) {
                    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Do you want to give up?" }) {
                        for (line in listOf("DO YOU WANT", "TO GIVE UP?")) Picture(data, remember(data) { rockText(data, line) }, pixel)
                    }
                    Slab("YES", onQuit)
                    // Where "give up" was, so that a double tap changes nothing.
                    Slab("NO") { if (asksToGiveUp) onContinue() else isGivingUp = false }
                } else {
                    Slab("CONTINUE", onContinue)
                    Slab(if (isMuted) "SOUND: OFF" else "SOUND: ON", onMute)
                    Slab("GIVE UP") { isGivingUp = true }
                }
            }
        }
    }
}

/** While the other phone does not answer. */
@Composable
internal fun WaitingMenu(data: GameData, text: String, onQuit: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val pixel = minOf(2.2.dp, maxWidth / WIDE_PANEL_WIDTH, maxHeight / PANEL_HEIGHT)
        Box(Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }, Alignment.Center) {
            Picture(data, remember(data) { wetSlab(data, WIDE_PANEL_WIDTH, PANEL_HEIGHT) }, pixel)
            Column(verticalArrangement = Arrangement.spacedBy(pixel * 6), horizontalAlignment = Alignment.CenterHorizontally) {
                for (line in rockLines(text, WAITING_LETTERS).take(3)) Picture(data, remember(data, line) { rockText(data, line) }, pixel)
                RockButton(data, remember(data) { rockSlab(data, SLAB_WIDTH, SLAB_HEIGHT, "GIVE UP") }, pixel, "Give up", onQuit)
            }
        }
    }
}

@Composable
internal fun StartHint(data: GameData, pixel: Dp, modifier: Modifier = Modifier) {
    Picture(data, remember(data) { rockText(data, "CLICK TO START") }, pixel, modifier)
}

@Composable
internal fun PauseButton(data: GameData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.padding(8.dp).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
            .background(Color.White.copy(alpha = 0.12f)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Pause" },
        Alignment.Center,
    ) { Picture(data, remember(data) { rockPause(data) }, 1.2.dp) }
}

private val ROWS = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
private const val KEY_WIDTH = 24
private const val WIDE_KEY_WIDTH = 36
private const val PAD_WIDTH = 10 * (KEY_WIDTH + 1) + 3

/** At most. */
internal val LETTER_PAD_HEIGHT = 190.dp

/** Only what a password or, with [hasSpace], a name can have. */
@Composable
internal fun LetterPad(data: GameData, hasSpace: Boolean, onKey: (Char) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth(), Alignment.TopCenter) {
        val pixel = minOf(2.2.dp, maxWidth / PAD_WIDTH)
        // Narrow keys stay high enough for a finger.
        val height = (42.dp / pixel).roundToInt()
        Column(Modifier.background(Color.Black).padding(pixel), Arrangement.spacedBy(pixel), Alignment.CenterHorizontally) {
            for (row in ROWS) Row(horizontalArrangement = Arrangement.spacedBy(pixel)) {
                for (c in row) {
                    val key = remember(data, height) { rockSlab(data, KEY_WIDTH, height, c.toString()) }
                    RockButton(data, key, pixel, c.toString()) { onKey(c) }
                }
                if (hasSpace && row == ROWS[2]) {
                    val space = remember(data, height) { rockSpace(data, KEY_WIDTH, height) }
                    RockButton(data, space, pixel, "Space") { onKey(' ') }
                }
                if (row == ROWS.last()) {
                    val back = remember(data, height) { rockBackspace(data, WIDE_KEY_WIDTH, height) }
                    RockButton(data, back, pixel, "Delete") { onKey(Input.BACKSPACE) }
                    val ok = remember(data, height) { rockSlab(data, WIDE_KEY_WIDTH, height, "OK") }
                    RockButton(data, ok, pixel, "OK") { onKey(Input.ENTER) }
                }
            }
        }
    }
}

/** Sinks by a pixel when pressed, and is lighter under the mouse or with the focus. */
@Composable
private fun RockButton(data: GameData, sprite: Sprite, pixel: Dp, description: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val isHovered by source.collectIsHoveredAsState()
    val isFocused by source.collectIsFocusedAsState()
    val light = if (isPressed) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.2f)
    Box(
        Modifier.clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Picture(
            data, sprite, pixel, Modifier.offset(y = if (isPressed) pixel else 0.dp),
            if (isPressed || isHovered || isFocused) ColorFilter.tint(light, BlendMode.SrcAtop) else null,
        )
    }
}

@Composable
private fun Picture(data: GameData, sprite: Sprite, pixel: Dp, modifier: Modifier = Modifier, filter: ColorFilter? = null) {
    val image = remember(data, sprite) { uploadPixels(sprite.toArgb(data.palette), sprite.width, sprite.height) }
    Canvas(modifier.size(pixel * sprite.width, pixel * sprite.height)) {
        drawImage(
            image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            colorFilter = filter, filterQuality = FilterQuality.None,
        )
    }
}
