package dev.pelotasplus.ugh.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.render.Direction
import dev.pelotasplus.ugh.render.Sprite
import dev.pelotasplus.ugh.render.rockArrow
import dev.pelotasplus.ugh.render.toArgb
import dev.pelotasplus.ugh.rules.Keys
import kotlin.math.roundToInt

enum class TouchKey { LEFT, RIGHT, DOWN, UP, FIRE }

class TouchButton(val player: Int, val key: TouchKey, val center: Offset, val radius: Float)

/**
 * On-screen buttons along the bottom of an area of [size] px; [dp] is the density. The left thumb steers, the right
 * one flies up and down and drops the stone. In team mode player 1 has the right half, player 2 the left, as on a keyboard.
 */
class TouchPad(size: Size, dp: Float, private val players: Int) {
    val buttons: List<TouchButton> = buildList {
        val width = size.width / players
        val r = minOf(44 * dp, width / 9.8f, size.height / 7)
        val bottom = size.height - r * 0.4f
        for (player in 0 until players) {
            val left = if (players == 2 && player == 0) width else 0f
            val right = left + width
            fun put(key: TouchKey, x: Float, y: Float, radius: Float) = add(TouchButton(player, key, Offset(x, y), radius))
            put(TouchKey.LEFT, left + 1.3f * r, bottom - 1.6f * r, r)
            put(TouchKey.RIGHT, left + 3.8f * r, bottom - 1.6f * r, r)
            put(TouchKey.UP, right - 1.5f * r, bottom - 3.1f * r, 1.15f * r)
            put(TouchKey.DOWN, right - 1.5f * r, bottom - 0.9f * r, 0.85f * r)
            put(TouchKey.FIRE, right - 3.8f * r, bottom - 1.3f * r, 0.9f * r)
        }
    }

    /** Thumbs miss: a button reaches a little beyond its picture. */
    fun buttonAt(p: Offset): TouchButton? = buttons
        .minBy { (p - it.center).getDistance() - it.radius }
        .takeIf { (p - it.center).getDistance() <= it.radius * REACH }

    /** By player, for all fingers down at [fingers]. */
    fun keys(fingers: List<Offset>): List<Keys> {
        val down = fingers.mapNotNull(::buttonAt)
        return List(2) { player ->
            fun on(key: TouchKey) = down.any { it.player == player && it.key == key }
            Keys(on(TouchKey.UP), on(TouchKey.DOWN), on(TouchKey.LEFT), on(TouchKey.RIGHT), on(TouchKey.FIRE))
        }
    }

    private companion object {
        const val REACH = 1.35f
    }
}

/** Its pictures come from the player's own copy. */
@Composable
internal fun TouchPadView(pad: TouchPad, data: GameData, fingers: List<Offset>, hasStone: List<Boolean>, modifier: Modifier = Modifier) {
    val images = remember(data) {
        fun image(sprite: Sprite) = uploadPixels(sprite.toArgb(data.palette), sprite.width, sprite.height)
        mapOf(
            TouchKey.LEFT to image(rockArrow(data, Direction.LEFT)),
            TouchKey.RIGHT to image(rockArrow(data, Direction.RIGHT)),
            TouchKey.UP to image(rockArrow(data, Direction.UP)),
            TouchKey.DOWN to image(rockArrow(data, Direction.DOWN)),
            TouchKey.FIRE to image(data.sprites[STONE]),
        )
    }
    Canvas(modifier) {
        val down = fingers.mapNotNull(pad::buttonAt)
        for (b in pad.buttons) {
            val isStone = b.key == TouchKey.FIRE
            val image = images.getValue(b.key)
            drawCircle(Color.Black.copy(alpha = 0.35f), b.radius, b.center)
            drawCircle(Color.White.copy(alpha = if (b in down) 0.35f else 0.12f), b.radius, b.center)
            // The game's pixels are a little higher than wide; the arrows are ours and square.
            val pixel = b.radius * 1.35f / image.width
            val width = pixel * image.width
            val height = pixel * image.height * if (isStone) 1.2f else 1f
            drawImage(
                image,
                dstOffset = IntOffset((b.center.x - width / 2).roundToInt(), (b.center.y - height / 2).roundToInt()),
                dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                alpha = if (isStone && !hasStone.getOrElse(b.player) { false }) 0.3f else 1f,
                filterQuality = FilterQuality.None,
            )
        }
    }
}

private const val STONE = 0x220
