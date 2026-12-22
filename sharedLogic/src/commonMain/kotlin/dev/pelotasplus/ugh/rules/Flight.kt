package dev.pelotasplus.ugh.rules

private const val MAX_SPEED = 0x1800
private const val WIND = 32
private const val SIDEWAYS = 63
private const val GRAVITY = 27
private const val LIFT = 70
private const val PIXEL = 32

/** Hull points tested against walls. */
private val HULL_X = intArrayOf(5, 17, 25, 5, 17, 25, 5, 25, 5, 25)
private val HULL_Y = intArrayOf(0, 0, 0, 19, 19, 19, 6, 6, 12, 12)

private fun World.hitsWall(column: Int, row: Int): Boolean =
    HULL_X.indices.any { isWall(column + HULL_X[it], row + HULL_Y[it]) }

/** Whole-pixel start of a 1/32 px position. */
private fun wholePixel(v: Int) = v and (PIXEL - 1).inv()

internal fun World.stepCraft(c: Craft) {
    val keys = c.keys
    val row = c.row
    val depth = depth(c)
    val flying = c.landed < 0
    c.thrust = if (flying && (keys.left || keys.right)) SIDEWAYS else 0
    if (depth < 0 && flying && keys.down || depth <= 0 && keys.up) c.thrust += 90

    fuel--
    var impact = 0
    if (flying) {
        if (depth < 0 && level.wind != 0) {
            c.speedX += if (level.wind == 1) -WIND else WIND
            c.speedY += WIND / 2
        }
        val push = if (keys.left) -SIDEWAYS else if (keys.right) SIDEWAYS else 0
        c.speedX = (c.speedX + push).coerceIn(-MAX_SPEED, MAX_SPEED)
        var target = (c.speedX shr 6) + c.x
        if (target !in -0x200..0x2600) {
            target = target.coerceIn(-0x200, 0x2600)
            c.speedX = 0
        }
        val stop = sweep(c.x, c.x shr 5, target) { hitsWall(it, row) }
        c.x = stop ?: target
        if (stop != null) {
            c.speedX = -c.speedX shr 1
            impact = abs(c.speedX shl 1)
        }
    }

    var v = c.speedY
    if (depth > 0) {
        fuel -= 2
        if (v > 0) {
            v -= 0xC1
        } else {
            v -= 0x15
            c.landed = -1
        }
    } else {
        val falling = depth < 0 && flying
        if (falling) {
            v += GRAVITY
            fuel -= 2
            if (keys.down) v += LIFT
        }
        if (keys.up && !(falling && keys.down)) {
            fuel -= 3
            v -= LIFT
            c.landed = -1
        }
    }
    c.speedY = v.coerceIn(-MAX_SPEED, MAX_SPEED)
    var target = (c.speedY shr 6) + c.y
    if (target !in -0x260..0x17E0) {
        target = target.coerceIn(-0x260, 0x17E0)
        c.speedY = 0
    }
    if (depth > 0 && (target shr 5) - waterRow + 18 <= 0) { // comes up: floats
        c.speedY = 0
        target = waterRow * PIXEL - 0x240
    }
    val column = c.x shr 5
    val stop = sweep(c.y, row, target) { hitsWall(column, it) }
    c.y = stop ?: target
    c.row = c.y shr 5
    val limit = data.constants.crashImpact[difficulty.original]
    val deadly = if (difficulty == Difficulty.SUPER_EASY) limit * 5 / 4 else limit
    if (stop != null) {
        c.speedY = -c.speedY shr 1
        impact = maxOf(impact, abs(c.speedY shl 1))
        if (c.speedY < 0 && impact < deadly) land(c, column)
    }
    if (impact >= deadly) endAttempt()
}

private fun World.land(c: Craft, column: Int) {
    val i = level.platforms.indexOfFirst { it.y == c.row + 20 && column + 16 in it.x1..it.x2 }
    if (i < 0) return
    c.landed = i
    c.speedX = 0
    c.speedY = 0
}

/**
 * Moves pixel by pixel from [from], whose pixel is [pixel], to [to]. Returns
 * where a wall stops it, or null. Going left or up it is put back one pixel
 * more than going right or down.
 */
private inline fun World.sweep(from: Int, pixel: Int, to: Int, hits: (Int) -> Boolean): Int? {
    if (to shr 5 == pixel) return null
    val forward = to > from
    val direction = if (forward) 1 else -1
    var at = from
    var next = pixel + direction
    while (true) {
        if (hits(next)) return wholePixel(at) + if (forward) 0 else PIXEL
        at += PIXEL * direction
        // The original's bug: left and up it tests only the first pixel, again and again.
        if (forward || !classic) next += direction
        if (if (forward) at >= to else at <= to) return null
    }
}

private fun abs(v: Int) = if (v < 0) -v else v
