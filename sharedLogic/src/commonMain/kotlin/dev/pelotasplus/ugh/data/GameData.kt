package dev.pelotasplus.ugh.data

import dev.pelotasplus.ugh.render.Palette
import dev.pelotasplus.ugh.render.Sprite

/** Everything taken from the player's own copy. Positions are 1/32 px unless a name says otherwise; times are 70 Hz frames. */
class GameData(
    val palette: Palette,
    val sprites: List<Sprite>,
    val pictures: List<Picture>,
    /** 100 screens of 20x16 tile (sprite) numbers. */
    val maps: List<IntArray>,
    /** 3 frames of 320 colours. */
    val waterLine: List<ByteArray>,
    val onePlayerLevels: List<Level>,
    val teamLevels: List<Level>,
    val animations: Animations,
    val cavemen: Map<CavemanType, CavemanStats>,
    val items: List<Item>,
    val constants: Constants,
    val texts: Texts,
    val highScores: List<HighScore>,
    val cutscenes: Map<CutsceneId, Cutscene>,
    val sounds: Map<SoundId, Sound>,
)

/** A 320x200 boot picture, in the order shown. */
class Picture(val pixels: ByteArray, val palette: Palette, val holdFrames: Int)

data class Position(val x: Int, val y: Int)

data class Level(
    val password: String,
    /** Placed from y = 0. */
    val title: List<TextLine>,
    val screen: Int,
    val cavemenNeeded: Int,
    /** 0 none, 1 to the left, 2 to the right. */
    val wind: Int,
    val waterLevel: Int,
    val waterSpeed: Int,
    val crafts: List<Position>,
    val platforms: List<Platform>,
    val actors: List<LevelActor>,
    val enemies: List<LevelEnemy>,
)

/** In pixels. */
data class Platform(val x1: Int, val x2: Int, val y: Int, val doorX: Int, val waitX: Int, val anchorX: Int, val sign: Int)

sealed interface LevelActor {
    data class Stone(val platform: Int) : LevelActor

    /** Rides from stop to stop; waits [waitFrames] before each ride. */
    data class Caveman(val type: CavemanType, val stops: List<Int>, val waitFrames: List<Int>) : LevelActor
}

sealed interface LevelEnemy {
    /** [items] index [GameData.items]. */
    data class Tree(val platform: Int, val items: List<Int>) : LevelEnemy
    data class Flyer(val waitFrames: Int, val speed: Int) : LevelEnemy
    data class Charger(val platform: Int, val speed: Int) : LevelEnemy
    data class Blower(val x: Int, val y: Int) : LevelEnemy
}

enum class CavemanType(internal val address: Int) {
    A(0x7720), A_SWIMMING(0x776A),
    B(0x77B4), B_SWIMMING(0x77FE),
    C(0x7848), C_SWIMMING(0x7892),
    ;

    internal companion object {
        fun at(address: Int) = entries.first { it.address == address }
    }
}

/** Size and hot spot in pixels. [becomes]: the other form, on falling in or getting out of the water. */
data class CavemanStats(
    val width: Int,
    val height: Int,
    val hotX: Int,
    val hotY: Int,
    val fare: Int,
    val minFare: Int,
    val swimFrames: Int,
    val cargoIcon: Int,
    val becomes: CavemanType,
)

enum class ItemKind { FUEL, LIFE, MULTIPLIER }

data class Item(val width: Int, val height: Int, val launch: Int, val value: Int, val sprite: Int, val kind: ItemKind)

/** Lists of sprite numbers. */
class Animations(
    val crafts: List<List<Int>>,
    val flyer: Sided,
    val flyerShot: Sided,
    val blower: List<Int>,
    val blowerOut: List<Int>,
    val tree: List<Int>,
    val treeHit: List<Int>,
    val charger: ChargerAnimations,
    val cavemen: Map<CavemanType, CavemanAnimations>,
)

class Sided(val left: List<Int>, val right: List<Int>)

class ChargerAnimations(val walk: Sided, val charge: Sided, val stop: Sided, val snort: Sided, val out: Sided)

/** For the swimming types [stand] is falling and sinking. */
class CavemanAnimations(
    val stand: List<Int>,
    val call: List<Int>,
    val walk: Sided,
    val outOfDoor: List<Int>,
    val intoDoor: List<Int>,
)

/** Lists are by difficulty: easy, medium, hard. */
class Constants(
    val crashImpact: List<Int>,
    val multiplierCap: List<Int>,
    val rngSeed: List<Int>,
    val flyerPoints: Int,
    val chargerPoints: Int,
    val blowerPoints: Int,
)

data class HighScore(val name: String, val score: Int)

enum class CutsceneId { TITLE, STORY, CREDITS, ENDING }

class Cutscene(val screen: Int, val waterRow: Int, val hasTitle: Boolean, val actors: List<CutsceneActor>)

/** Starts at [x], [y] px. */
class CutsceneActor(
    val x: Int,
    val y: Int,
    val framesPerStep: Int,
    val special: CutsceneSpecial?,
    val script: List<CutsceneStep>,
)

enum class CutsceneSpecial { ENDS_SCENE_WHEN_HIDDEN, CROPPED_AT_RIGHT_EDGE }

sealed interface CutsceneStep {
    /** Moves are 1/8 px. */
    data class Show(val sprite: Int, val dx: Int, val dy: Int) : CutsceneStep
    data class Repeat(val times: Int) : CutsceneStep
    data object EndRepeat : CutsceneStep

    companion object {
        /** [Show.sprite] value that hides the actor. */
        const val HIDDEN = 0x7FFF
    }
}
