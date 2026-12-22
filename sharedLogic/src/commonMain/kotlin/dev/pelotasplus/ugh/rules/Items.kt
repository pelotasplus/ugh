package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.ItemKind

private const val LIE_FRAMES = 560
private const val HEIGHT = 16

/** Throws item [kind] up, centred on [x], [y]. Lost when all places are taken. */
internal fun World.launch(kind: Int, x: Int, y: Int, speedX: Int, up: Int) {
    val slot = items.indexOfLast { it == null }
    if (slot < 0) return
    val item = data.items[kind]
    items[slot] = FlyingItem(kind, item.sprite, x - item.width * 32, y - item.height * 16, speedX, -(up + item.launch))
}

internal fun World.stepItems() {
    for (i in items.indices.reversed()) {
        val item = items[i] ?: continue
        if (!(if (item.lies) lie(item) else fly(item))) items[i] = null
    }
}

/** False when it is gone. */
private fun World.fly(t: FlyingItem): Boolean {
    val x = t.x + t.speedX
    if (x !in -0x1FF until World.RIGHT) return false
    t.x = x
    t.speedY += 3
    val oldFoot = (t.y shr 5) + HEIGHT
    val y = t.y + t.speedY
    if (t.speedY >= 0 && y >= World.BOTTOM) return false
    t.y = y
    if (t.speedY < 0) return true
    val foot = (y shr 5) + HEIGHT
    val platform = level.platforms.firstOrNull { it.y in oldFoot + 1..foot && (x shr 5) + 8 in it.x1..it.x2 + 1 }
    if (platform != null) {
        t.y = (platform.y - HEIGHT) * 32
        t.timeLeft = LIE_FRAMES
        t.lies = true
    }
    return true
}

private fun World.lie(t: FlyingItem): Boolean {
    if (--t.timeLeft == 0) return false
    if (touching(t.x, t.y, 8, HEIGHT, 3, 3) == null) return true
    val item = data.items[t.kind]
    when (item.kind) {
        ItemKind.FUEL -> fuel = minOf(fuel + item.value, World.FULL_TANK)
        ItemKind.LIFE -> lives = minOf(lives + item.value, 99)
        ItemKind.MULTIPLIER -> if (multiplier < data.constants.multiplierCap[difficulty.original]) multiplier++
    }
    return false
}
