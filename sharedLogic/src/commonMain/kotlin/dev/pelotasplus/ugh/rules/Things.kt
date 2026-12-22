package dev.pelotasplus.ugh.rules

import dev.pelotasplus.ugh.data.CavemanType
import dev.pelotasplus.ugh.data.LevelEnemy
import dev.pelotasplus.ugh.data.Platform

// The state of one attempt at a level. Positions are the top left corner in
// 1/32 px, speeds of falling things in 1/32 px per frame, sprite -1 = not drawn.

/** Held keys of one player. */
data class Keys(
    val up: Boolean = false,
    val down: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false,
    val fire: Boolean = false,
) {
    companion object {
        val NONE = Keys()
    }
}

/** [speedX] and [speedY] are in 1/2048 px per frame, unlike everybody else's. */
class Craft(internal val index: Int, x: Int, y: Int) {
    var x = x; internal set
    var y = y; internal set

    /** Pixel row; a charger's throw moves only [y]. */
    var row = y shr 5; internal set
    var speedX = 0; internal set
    var speedY = 0; internal set

    /** Platform it stands on, or -1. */
    var landed = -1; internal set

    /** HUD icon of the passenger, [STONE_CARGO], or 0. */
    var cargo = 0; internal set

    /** HUD icon of the destination. */
    var sign = 0; internal set
    var fare = 0; internal set
    var minFare = 0; internal set
    var sprite = sprite(index); internal set
    internal var thrust = 0
    internal var rotor = -1
    internal var keys = Keys.NONE

    val isEmpty get() = cargo == 0
    val hasStone get() = cargo == STONE_CARGO

    companion object {
        /** With a still rotor. */
        internal fun sprite(player: Int) = 0xDA + 6 * player

        const val STONE_CARGO = 4
    }
}

/** Something with a running list of sprites. */
abstract class Animated {
    var sprite = -1; internal set
    internal var frame = 0
    internal var frameTimer = 0

    internal fun restart() {
        frame = -1
        frameTimer = 1
    }

    /** Next sprite of [list] each [rate] frames. True on a step; [onEnd] instead of starting over. */
    internal inline fun animate(list: List<Int>, rate: Int, onEnd: () -> Unit): Boolean {
        if (--frameTimer != 0) return false
        frameTimer = rate
        if (++frame >= list.size) {
            onEnd()
            return true
        }
        sprite = list[frame]
        return true
    }

    internal fun loop(list: List<Int>, rate: Int): Boolean = animate(list, rate) {
        frame = 0
        sprite = list[0]
    }
}

enum class ActorState {
    HIDDEN, OUT_OF_DOOR, WAIT, SHOW_SIGN, PUZZLED, WALK_TO_CRAFT, RIDE, TO_DOOR, INTO_DOOR, GONE,
    FALL, FLOAT, SIGN_AFLOAT, PUZZLED_AFLOAT, SWIM, SINK,
    STONE_LIES, STONE_ABOARD, STONE_FALLS,
}

/** A caveman, or the stone when [type] is null. */
class Actor(type: CavemanType?, internal val stops: List<Int>, internal val waits: List<Int>) : Animated() {
    var type = type; internal set
    var state = ActorState.HIDDEN; internal set
    var x = 0; internal set
    var y = 0; internal set

    /** Where he was last drawn, in pixels. He decides with these. */
    var pixelX = 0; internal set
    var pixelY = 0; internal set

    /** Sprite of the speech bubble, or -1. */
    var bubble = -1; internal set
    internal var leg = 0
    internal var from = 0
    internal var to = 0
    internal var timer = 0

    /** Aboard: the craft. */
    internal var craft = 0

    /** Frames to wait; for the falling stone its horizontal speed. */
    internal var delay = 0
    internal var speedY = 0

    /** Frames left for a quick delivery. */
    internal var hurry = 0

    val isStone get() = type == null
}

enum class EnemyState {
    FLYER_AWAY, FLYER_CRIES, FLYER_FLIES, FLYER_FALLS,
    CHARGER_WALKS, CHARGER_SNORTS, CHARGER_CHARGES, CHARGER_STOPS, CHARGER_OUT,
    BLOWER_BLOWS, BLOWER_OUT,
    TREE_STANDS, TREE_SHAKEN, TREE_BARE,
}

class Enemy(val kind: LevelEnemy, internal val platform: Int, x: Int, y: Int) : Animated() {
    var x = x; internal set
    var y = y; internal set
    var state = EnemyState.TREE_STANDS; internal set
    internal var speed = 0
    internal var facesRight = false

    /** Flyer: the craft it goes for. */
    internal var target = 1

    /** Flyer falling and charger charging: extra speed. Else frames left. */
    internal var timer = 0

    /** Tree: the next one to drop. */
    internal var nextItem = 0
}

/** [kind] is an index into the imported items. */
class FlyingItem(val kind: Int, val sprite: Int, x: Int, y: Int, internal var speedX: Int, internal var speedY: Int) {
    var x = x; internal set
    var y = y; internal set

    /** Only then it can be taken. */
    var lies = false; internal set
    internal var timeLeft = 0
}

class PlatformState(val place: Platform) {
    /** Index of the caveman in front of the door, or -1. */
    internal var owner = -1
}
