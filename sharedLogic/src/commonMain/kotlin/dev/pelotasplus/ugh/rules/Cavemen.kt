package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.CavemanAnimations
import dev.pelotasplus.ugh.data.CavemanStats
import dev.pelotasplus.ugh.data.CavemanType
import dev.pelotasplus.ugh.data.SoundId
import dev.pelotasplus.ugh.rules.ActorState.*

private const val STEP_FRAMES = 7 // one pixel, one sprite
private const val BUBBLE_FRAMES = 140
private const val HURRY_FRAMES = 200
private const val FIRST_BUBBLE = 0x10C
private const val LAST_BUBBLE = 0x111
private const val QUESTION_MARK = 0x112
private const val GRAVITY = 39
private const val MAX_FALL = 0x1800
private const val HEART = 10

private val Actor.caveman: CavemanType get() = type!!
private fun World.stats(a: Actor): CavemanStats = data.cavemen.getValue(a.caveman)
private fun World.pictures(a: Actor): CavemanAnimations = data.animations.cavemen.getValue(a.caveman)

private val CavemanType.swims
    get() = this == CavemanType.A_SWIMMING || this == CavemanType.B_SWIMMING || this == CavemanType.C_SWIMMING

internal fun World.stepActor(a: Actor, index: Int) {
    when (a.state) {
        HIDDEN -> hidden(a, index)
        OUT_OF_DOOR -> a.animate(pictures(a).outOfDoor, STEP_FRAMES) { startWaiting(a) }
        WAIT -> waitForCraft(a)
        SHOW_SIGN -> holdSign(a)
        PUZZLED -> puzzled(a)
        WALK_TO_CRAFT -> walkToCraft(a)
        RIDE -> ride(a)
        TO_DOOR -> walkToDoor(a)
        INTO_DOOR -> intoDoor(a)
        GONE -> Unit
        FALL -> fall(a)
        FLOAT -> float(a)
        SIGN_AFLOAT -> signAfloat(a)
        PUZZLED_AFLOAT -> puzzledAfloat(a)
        SWIM -> swim(a)
        SINK -> sink(a)
        STONE_LIES -> stoneLies(a)
        STONE_ABOARD -> stoneAboard(a)
        STONE_FALLS -> stoneFalls(a)
    }
}

// ---- on foot

internal fun World.nextLeg(a: Actor) {
    if (a.leg == a.stops.lastIndex) {
        if (cavemenLeft > 0 && --cavemenLeft == 0) {
            fade = -2
            brightness -= 2
            isCleared = true
        }
        a.sprite = -1
        a.state = GONE
        return
    }
    a.from = a.stops[a.leg]
    a.to = a.stops[a.leg + 1]
    a.delay = a.waits[a.leg]
    a.state = HIDDEN
}

private fun World.hidden(a: Actor, index: Int) {
    a.sprite = -1
    if (a.delay != 0 && --a.delay != 0) return
    val platform = platforms[a.from]
    if (platform.owner >= 0) return
    platform.owner = index
    a.pixelX = platform.place.doorX - stats(a).width
    a.pixelY = platform.place.y - stats(a).height
    a.x = a.pixelX * 32
    a.y = a.pixelY * 32
    a.restart()
    a.state = OUT_OF_DOOR
}

private fun startWaiting(a: Actor) {
    a.restart()
    a.timer = -1
    a.bubble = -1
    a.state = WAIT
}

/** The water has reached him. */
private fun World.getsWet(a: Actor): Boolean {
    val height = stats(a).height
    if ((height shr 1) + a.pixelY - waterRow < 0) return false
    a.y = (waterRow + height) * 32
    return fallIn(a)
}

/** A flying craft has hit him. */
private fun World.runOver(a: Actor): Boolean {
    val s = stats(a)
    return touching(a.x, a.y, s.width, s.height, s.hotX, s.hotY)?.landed == -1 && fallIn(a)
}

private fun World.fallIn(a: Actor): Boolean {
    a.type = stats(a).becomes
    platforms[a.from].owner = -1
    a.restart()
    a.bubble = -1
    a.speedY = 0
    a.state = FALL
    return true
}

private fun World.emptyCraftAt(platform: Int) = crafts.any { it.landed == platform && it.isEmpty }

/**
 * The craft he deals with. The original takes the first one on his platform
 * and looks at its cargo too late or never; fixed, it is the first empty one.
 */
private fun World.craftFor(a: Actor) = crafts.firstOrNull { it.landed == a.from && (classic || it.isEmpty) }

private fun World.walk(a: Actor, left: Boolean, moves: Boolean) {
    val list = pictures(a).walk.let { if (left) it.left else it.right }
    if (a.frame >= list.size) a.frame = 0
    a.sprite = list[a.frame]
    if (moves) a.x += if (left) -32 else 32
}

/** Walks to his place first. */
private fun World.waitForCraft(a: Actor) {
    if (getsWet(a)) return
    if (--a.frameTimer == 0) {
        a.frameTimer = STEP_FRAMES
        a.frame++
        val distance = a.pixelX + stats(a).width - platforms[a.from].place.waitX
        if (distance != 0) {
            a.timer = 0
            walk(a, left = distance > 0, moves = true)
        } else {
            val list = pictures(a).stand
            if (a.timer != 1 || a.frame >= list.size) a.frame = 0
            a.sprite = list[a.frame]
            a.timer = 1
        }
    }
    if (!runOver(a) && emptyCraftAt(a.from)) showSign(a)
}

private fun showSign(a: Actor) {
    a.restart()
    a.timer = BUBBLE_FRAMES
    a.bubble = minOf(FIRST_BUBBLE + a.to, LAST_BUBBLE)
    a.state = if (a.caveman.swims) SIGN_AFLOAT else SHOW_SIGN
}

private fun startPuzzling(a: Actor) {
    a.restart()
    a.timer = BUBBLE_FRAMES
    a.bubble = QUESTION_MARK
    a.state = if (a.caveman.swims) PUZZLED_AFLOAT else PUZZLED
}

private fun goToCraft(a: Actor) {
    a.restart()
    a.bubble = -1
    a.state = if (a.caveman.swims) SWIM else WALK_TO_CRAFT
}

private fun World.holdSign(a: Actor) {
    if (getsWet(a) || runOver(a)) return
    val c = craftFor(a)
    if (c == null || !c.isEmpty) return startPuzzling(a)
    a.loop(pictures(a).call, STEP_FRAMES)
    if (--a.timer == 0) goToCraft(a)
}

private fun World.puzzled(a: Actor) {
    if (getsWet(a) || runOver(a)) return
    a.loop(pictures(a).call, STEP_FRAMES)
    if (--a.timer != 0) return
    if (emptyCraftAt(a.from)) showSign(a) else startWaiting(a)
}

private fun World.walkToCraft(a: Actor) {
    if (getsWet(a) || runOver(a)) return
    craftFor(a)?.let { approach(a, it) } ?: startPuzzling(a)
}

private fun World.approach(a: Actor, c: Craft) {
    val moves = --a.frameTimer == 0
    if (moves) {
        a.frameTimer = STEP_FRAMES
        a.frame++
    }
    val distance = a.pixelX + stats(a).width - 16 - (c.x shr 5)
    if (distance != 0) walk(a, left = distance > 0, moves) else board(a, c)
}

private fun World.board(a: Actor, c: Craft) {
    c.fare = stats(a).fare
    c.minFare = stats(a).minFare
    if (a.caveman.swims) a.type = stats(a).becomes
    c.cargo = stats(a).cargoIcon
    c.sign = platforms[a.to].place.sign
    a.state = RIDE
    a.craft = c.index
    a.sprite = -1
    a.hurry = HURRY_FRAMES
    platforms[a.from].owner = -1
}

private fun World.ride(a: Actor) {
    val c = crafts[a.craft]
    if (c.fare > c.minFare) c.fare--
    if (a.hurry > 0) a.hurry--
    if (c.landed != a.to) return
    c.cargo = 0
    c.sign = 0
    a.x = c.x + (16 - stats(a).width) * 32
    a.y = (platforms[a.to].place.y - stats(a).height) * 32
    score += c.fare * multiplier
    deliveries++
    if (a.hurry != 0 && multiplier < data.constants.multiplierCap[difficulty.original]) {
        launch(HEART, c.x + 0x200, c.y + 0x140, 0, 0)
        play(SoundId.ITEM)
    }
    a.restart()
    a.state = TO_DOOR
}

private fun World.walkToDoor(a: Actor) {
    if (--a.frameTimer != 0) return
    a.frameTimer = STEP_FRAMES
    a.frame++
    val door = platforms[a.to].place.doorX
    val width = stats(a).width
    val distance = a.pixelX + width - door // on the first step still from where he boarded
    if (distance != 0) {
        walk(a, left = distance > 0, moves = true)
        if ((a.x shr 5) + width != door) return
    }
    a.restart()
    a.state = INTO_DOOR
}

private fun World.intoDoor(a: Actor) {
    val list = pictures(a).intoDoor
    if (a.loop(list, STEP_FRAMES) && a.frame == list.lastIndex) {
        a.leg++
        nextLeg(a)
    }
}

// ---- in the water

private fun World.fall(a: Actor) {
    a.loop(pictures(a).stand, STEP_FRAMES)
    val height = stats(a).height
    a.speedY += if (a.pixelY - height - waterRow < 0) GRAVITY else if (a.speedY > 0) -0x175 else -0x5C
    a.speedY = a.speedY.coerceIn(-MAX_FALL, MAX_FALL)
    a.y += a.speedY shr 6
    if (a.speedY < 0 && (a.y shr 5) - height <= waterRow) {
        a.y = (waterRow - height) * 32
        a.restart()
        a.delay = stats(a).swimFrames
        a.state = FLOAT
    }
}

private fun World.bob(a: Actor) {
    if (a.pixelY != waterRow) a.y = (waterRow - stats(a).height) * 32
}

private fun World.float(a: Actor) {
    a.loop(pictures(a).call, STEP_FRAMES)
    bob(a)
    val looksOut = a.caveman != CavemanType.B_SWIMMING
    if (looksOut && crafts.any { it.speedY == 0 && it.isEmpty && depth(it) == 0 }) return showSign(a)
    if (--a.delay == 0) startSinking(a)
}

private fun startSinking(a: Actor) {
    a.restart()
    a.bubble = -1
    a.speedY = 0
    a.state = SINK
}

private fun World.sink(a: Actor) {
    a.loop(pictures(a).stand, STEP_FRAMES)
    a.speedY += GRAVITY
    val y = a.y + (a.speedY shr 6)
    if (y in 0 until World.BOTTOM) {
        a.y = y
    } else {
        a.state = GONE
        a.sprite = -1
    }
}

private fun World.signAfloat(a: Actor) {
    bob(a)
    if (crafts.all { depth(it) != 0 }) return startPuzzling(a)
    a.loop(pictures(a).call, STEP_FRAMES)
    if (--a.timer == 0) goToCraft(a)
}

private fun World.puzzledAfloat(a: Actor) {
    bob(a)
    a.loop(pictures(a).call, STEP_FRAMES)
    if (--a.timer == 0) startSinking(a)
}

private fun World.swim(a: Actor) {
    bob(a)
    crafts.firstOrNull { it.isEmpty && depth(it) == 0 }?.let { approach(a, it) } ?: startPuzzling(a)
}
