package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.SoundId

private const val LYING = 0x220
private const val FALLING = 0x221
private const val BOUNCED = 0x222
private const val STONE_SIGN = 7

internal fun lieDown(a: Actor) {
    a.restart()
    a.state = ActorState.STONE_LIES
}

internal fun World.stoneLies(a: Actor) {
    val c = touching(a.x, a.y, 8, World.STONE_HEIGHT, 3, 2)
    if (c != null && c.isEmpty) {
        c.cargo = Craft.STONE_CARGO
        c.sign = STONE_SIGN
        a.craft = c.index
        a.sprite = -1
        a.state = ActorState.STONE_ABOARD
    } else {
        a.sprite = LYING
    }
}

internal fun World.stoneAboard(a: Actor) {
    val c = crafts[a.craft]
    if (!c.keys.fire) return
    c.cargo = 0
    c.sign = 0
    a.delay = c.speedX shr 5
    a.speedY = c.speedY shr 5
    a.x = c.x + 0x100
    a.y = c.y + 0x90
    a.sprite = FALLING
    a.state = ActorState.STONE_FALLS
    play(SoundId.STONE)
}

internal fun World.stoneFalls(a: Actor) {
    val x = a.x + a.delay
    if (x !in -0x1FF until World.RIGHT) return lose(a)
    a.x = x
    a.speedY += 2
    if (a.speedY < 0) { // rising, it passes platforms
        a.y += a.speedY
        return
    }
    val y = a.y + a.speedY
    if (y >= World.BOTTOM) return lose(a)
    val oldFoot = (a.y shr 5) + World.STONE_HEIGHT
    val foot = (y shr 5) + World.STONE_HEIGHT
    a.y = y
    val platform = level.platforms.firstOrNull { it.y in oldFoot..foot && (x shr 5) + 8 in it.x1..it.x2 } ?: return
    a.y = (platform.y - World.STONE_HEIGHT) * 32
    lieDown(a)
}

private fun lose(a: Actor) {
    a.sprite = -1
    a.state = ActorState.GONE
}

/** The falling stone, if it hits [e]. */
internal fun World.stoneHitting(e: Enemy): Actor? = actors.firstOrNull { a ->
    a.state == ActorState.STONE_FALLS && a.speedY >= 0 && a.y - e.y in -0x100..0x280 && a.x - e.x in -0x180..0x340
}

internal fun bounceOff(stone: Actor) {
    stone.speedY = -stone.speedY
    stone.sprite = BOUNCED
}
