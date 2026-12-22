package dev.pelotasplus.ugh.render

import dev.pelotasplus.ugh.data.GameData
import dev.pelotasplus.ugh.data.fontSprite
import kotlin.math.abs

// The original has no buttons, so these are carved from the stone of its logo, lit from the top left like all its art.

private const val LOGO = 0xD6

// A plain piece of the logo's stone.
private const val ROCK_X = 41
private const val ROCK_Y = 36
private const val ROCK_SIZE = 16

// The palette's sandstone, dark to light.
private const val DARKEST = 1
private const val LIGHTEST = 11

private const val SIGN_SIZE = 26
private const val LETTER = 16
private const val UNDER_WATER = 0x40

enum class Direction { UP, RIGHT, DOWN, LEFT }

fun rockArrow(data: GameData, direction: Direction): Sprite = carve(data, SIGN_SIZE, SIGN_SIZE) { x, y ->
    val middle = (SIGN_SIZE - 1) / 2f
    // As if it pointed up: how far off the axis, and how far from the tip.
    val (off, along) = when (direction) {
        Direction.UP -> x - middle to y
        Direction.DOWN -> x - middle to SIGN_SIZE - 1 - y
        Direction.LEFT -> y - middle to x
        Direction.RIGHT -> y - middle to SIGN_SIZE - 1 - x
    }
    when (along) {
        in 1..14 -> abs(off) < minOf(along + 1.5f, 12f)
        in 15..23 -> abs(off) < 6
        else -> false
    }
}

/** Two bars. */
fun rockPause(data: GameData): Sprite =
    carve(data, SIGN_SIZE, SIGN_SIZE) { x, y -> y in 3..22 && (x in 4..11 || x in 14..21) }

/** A roughly hewn slab with [label] on it in the game's letters, silver as under water. */
fun rockSlab(data: GameData, width: Int, height: Int, label: String = ""): Sprite {
    val slab = carve(data, width, height) { x, y -> isSlab(x, y, width, height) }
    slab.write(data, label, UNDER_WATER)
    return slab
}

/** [text] in the game's gold letters, to lie on stone. */
fun rockText(data: GameData, text: String): Sprite {
    val width = LETTER * text.length + 2
    val height = LETTER + 2
    return Sprite(width, height, ByteArray(width * height)).also { it.write(data, text, 0) }
}

/** In the middle, with a dark outline. */
private fun Sprite.write(data: GameData, label: String, tint: Int) {
    val left = (width - LETTER * label.length) / 2
    val top = (height - LETTER + 1) / 2
    fun letter(x: Int, y: Int): Int {
        val i = (x - left).floorDiv(LETTER)
        if (i !in label.indices) return 0
        val letter = data.sprites[fontSprite(label[i])]
        val lx = x - left - i * LETTER
        val ly = y - top
        return if (lx < letter.width && ly in 0 until letter.height) letter.pixels[ly * letter.width + lx].toInt() else 0
    }
    for (y in 0 until height) for (x in 0 until width) {
        val color = letter(x, y)
        val isOutline = letter(x - 1, y) != 0 || letter(x + 1, y) != 0 || letter(x, y - 1) != 0 || letter(x, y + 1) != 0
        if (color != 0) pixels[y * width + x] = (color or tint).toByte()
        else if (isOutline) pixels[y * width + x] = DARKEST.toByte()
    }
}

/** The same with an arrow to the left. */
fun rockBackspace(data: GameData, width: Int, height: Int): Sprite {
    val slab = carve(data, width, height) { x, y -> isSlab(x, y, width, height) }
    slab.engrave { x, y ->
        val along = x - (width - 14) / 2
        val off = abs(y - height / 2)
        along in 0..5 && off <= along || along in 6..13 && off <= 2
    }
    return slab
}

/** The same with the usual sign for a space, an open box. */
fun rockSpace(data: GameData, width: Int, height: Int): Sprite {
    val slab = carve(data, width, height) { x, y -> isSlab(x, y, width, height) }
    slab.engrave { x, y ->
        val across = x - (width - 14) / 2
        val down = y - height / 2
        across in 0..13 && down in 0..4 && (down >= 3 || across < 2 || across > 11)
    }
    return slab
}

/** Bare stone in the colours the game gives it under water. */
fun wetSlab(data: GameData, width: Int, height: Int): Sprite {
    val slab = rockSlab(data, width, height)
    return Sprite(width, height, ByteArray(slab.pixels.size) { i ->
        slab.pixels[i].toInt().let { if (it == 0) 0 else it or UNDER_WATER }.toByte()
    })
}

private fun isSlab(x: Int, y: Int, width: Int, height: Int): Boolean {
    fun chip(v: Int) = if (v / 9 * 5 % 7 < 3) 1 else 0
    val dx = minOf(x - chip(y), width - 1 - x - chip(y + 20))
    val dy = minOf(y - chip(x), height - 1 - y - chip(x + 30))
    return dx >= 0 && dy >= 0 && dx + dy >= 3
}

private fun carve(data: GameData, width: Int, height: Int, inside: (Int, Int) -> Boolean): Sprite {
    // Steps to the edge, up to 4.
    var depths = IntArray(width * height) { if (inside(it % width, it / width)) 1 else 0 }
    fun depth(x: Int, y: Int) = if (x in 0 until width && y in 0 until height) depths[y * width + x] else 0
    for (step in 1..3) depths = IntArray(depths.size) { i ->
        val x = i % width
        val y = i / width
        val isDeeper = depths[i] == step &&
            minOf(depth(x - 1, y), depth(x + 1, y), minOf(depth(x, y - 1), depth(x, y + 1))) == step
        if (isDeeper) step + 1 else depths[i]
    }

    val logo = data.sprites[LOGO]
    fun rock(x: Int, y: Int): Int {
        fun mirrored(v: Int) = (v % (2 * ROCK_SIZE)).let { if (it < ROCK_SIZE) it else 2 * ROCK_SIZE - 1 - it }
        val color = logo.pixels[(ROCK_Y + mirrored(y)) * logo.width + ROCK_X + mirrored(x)].toInt() and 0x3F
        return if (color in DARKEST..LIGHTEST) color else (DARKEST + LIGHTEST) / 2
    }

    return Sprite(width, height, ByteArray(width * height) { i ->
        val x = i % width
        val y = i / width
        val depth = depths[i]
        // The slope at the edge: positive where it faces the light.
        val slope = depth(x + 1, y) + depth(x, y + 1) - depth(x - 1, y) - depth(x, y - 1)
        when {
            depth == 0 -> 0
            depth == 1 -> if (slope > 0) 4 else DARKEST
            depth == 4 || slope == 0 -> rock(x, y).coerceIn(DARKEST, LIGHTEST)
            else -> (rock(x, y) + if (slope > 0) 2 else -3).coerceIn(DARKEST, LIGHTEST)
        }.toByte()
    })
}

/** Dark where [cut], with light on the far edge. */
private fun Sprite.engrave(cut: (Int, Int) -> Boolean) {
    for (y in 1 until height) for (x in 1 until width) {
        val i = y * width + x
        if (cut(x, y)) pixels[i] = DARKEST.toByte()
        else if (pixels[i] > 0 && cut(x - 1, y - 1)) pixels[i] = LIGHTEST.toByte()
    }
}

/** Transparent where the sprite is. */
fun Sprite.toArgb(palette: Palette): IntArray =
    IntArray(pixels.size) { i -> (pixels[i].toInt() and 0xFF).let { if (it == 0) 0 else palette.argb(it) } }
